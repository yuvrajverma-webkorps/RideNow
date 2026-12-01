(() => {
    const API = '/api/v1';
    const SESSION_TOKEN = 'ridenow.token';
    const SESSION_USER = 'ridenow.user';
    const $ = (selector, root = document) => root.querySelector(selector);

    function readSession() {
        try {
            return {
                token: localStorage.getItem(SESSION_TOKEN) || '',
                user: JSON.parse(localStorage.getItem(SESSION_USER) || 'null')
            };
        } catch {
            return {token: '', user: null};
        }
    }

    let session = readSession();
    const decodeJwt = token => {
        try {
            const value = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
            return JSON.parse(decodeURIComponent(escape(atob(value))));
        } catch {
            return {};
        }
    };
    const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, char => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;'
    }[char]));
    const pretty = value => String(value || '').toLowerCase().replaceAll('_', ' ').replace(/\b\w/g, char => char.toUpperCase());
    const money = value => value == null ? '—' : new Intl.NumberFormat(undefined, {
        style: 'currency',
        currency: 'USD',
        maximumFractionDigits: 2
    }).format(Number(value));

    function toast(message, isError = false) {
        let node = $('#global-toast');
        if (!node) {
            node = document.createElement('div');
            node.id = 'global-toast';
            node.className = 'toast';
            node.setAttribute('role', 'status');
            node.setAttribute('aria-live', 'polite');
            document.body.append(node);
        }
        node.textContent = message;
        node.classList.toggle('error', isError);
        node.classList.add('visible');
        clearTimeout(toast.timer);
        toast.timer = setTimeout(() => node.classList.remove('visible'), 4200);
    }

    function locationPermissionHelp() {
        if (window.isSecureContext === false) {
            return 'Your browser will not show a location prompt on this address because it is not secure. Location works on localhost or an HTTPS website. If you opened RideNow from another computer or phone using a local IP address, use a trusted HTTPS address instead.';
        }
        if (!navigator.geolocation) {
            return 'This browser does not provide location access. Try a current version of Chrome, Edge, Firefox, or Safari.';
        }
        return 'Choose “Use my location” or “Go online” to ask your browser for location access. Your browser only shows this prompt after you choose a location feature.';
    }

    function locationErrorMessage(error) {
        if (window.isSecureContext === false) return locationPermissionHelp();
        if (!navigator.geolocation) return locationPermissionHelp();
        switch (error?.code) {
            case 1:
                return 'Location access was blocked. Select the site icon beside the address, set Location to Allow, and check that location services are enabled on your computer. Reload RideNow and try again.';
            case 2:
                return 'Your computer could not find its location. Turn on the computer’s location services, check the network connection, then try again.';
            case 3:
                return 'Finding your location took too long. Check that computer location services are on, then try again.';
            default:
                return error?.message || 'RideNow could not read your location. Check browser and computer location settings, then try again.';
        }
    }

    function getCurrentPosition(options = {}) {
        return new Promise((resolve, reject) => {
            const readinessIssue = locationPermissionHelp();
            if (window.isSecureContext === false || !navigator.geolocation) {
                reject(new Error(readinessIssue));
                return;
            }
            navigator.geolocation.getCurrentPosition(resolve, error => {
                reject(new Error(locationErrorMessage(error)));
            }, {
                enableHighAccuracy: true,
                timeout: 15000,
                maximumAge: 5000,
                ...options
            });
        });
    }

    async function api(path, options = {}) {
        const headers = {Accept: 'application/json', ...(options.body ? {'Content-Type': 'application/json'} : {}), ...(session.token ? {Authorization: `Bearer ${session.token}`} : {}), ...(options.headers || {})};
        const response = await fetch(`${API}${path}`, {...options, headers});
        if (response.status === 204) return null;
        const type = response.headers.get('content-type') || '';
        const data = type.includes('json') ? await response.json().catch(() => null) : await response.text().catch(() => '');
        if (!response.ok) {
            const bodyText = typeof data === 'string' ? data.trim() : '';
            const isHtmlError = type.includes('text/html') || /^<!doctype\s+html|^<html\b/i.test(bodyText);
            const unavailable = [502, 503, 504].includes(response.status);
            const message = isHtmlError || unavailable
                ? 'RideNow could not reach the server. Please wait a moment and try again.'
                : typeof data === 'string' ? bodyText : data?.message || data?.error;
            const error = new Error(message || `Request failed (${response.status})`);
            error.status = response.status;
            error.responseBody = data;
            throw error;
        }
        return data;
    }

    function pageForRole(role) {
        return ({PASSENGER: '/rider.html', DRIVER: '/driver.html', ADMIN: '/admin.html'})[role] || '/';
    }

    function setSession(token, extra = {}) {
        const claims = decodeJwt(token);
        session = {
            token,
            user: {...claims, ...extra, email: extra.email || claims.email || '', role: extra.role || claims.role || ''}
        };
        localStorage.setItem(SESSION_TOKEN, token);
        localStorage.setItem(SESSION_USER, JSON.stringify(session.user));
    }

    function signOut() {
        session = {token: '', user: null};
        localStorage.removeItem(SESSION_TOKEN);
        localStorage.removeItem(SESSION_USER);
        location.assign('/');
    }

    function authDialog() {
        if ($('#auth-dialog')) return;
        const dialog = document.createElement('dialog');
        dialog.id = 'auth-dialog';
        dialog.className = 'auth-dialog';
        dialog.setAttribute('aria-labelledby', 'auth-heading');
        dialog.innerHTML = `<form method="dialog" class="dialog-close-row"><button class="icon-button" aria-label="Close sign in">×</button></form>
      <p class="eyebrow">WELCOME TO RIDENOW</p><h2 id="auth-heading">Sign in to continue</h2>
      <div class="auth-switch" role="tablist" aria-label="Choose account type">
        <button type="button" role="tab" data-auth-mode="login" aria-selected="true">Sign in</button>
        <button type="button" role="tab" data-auth-mode="passenger">Passenger account</button>
        <button type="button" role="tab" data-auth-mode="driver">Driver + vehicle</button>
      </div><div id="auth-form-host"></div>`;
        document.body.append(dialog);
        dialog.addEventListener('click', event => {
            if (event.target === dialog) dialog.close();
        });
        dialog.addEventListener('click', event => {
            const button = event.target.closest('[data-auth-mode]');
            if (button) renderAuth(button.dataset.authMode);
        });
        renderAuth('login');
    }

    function renderAuth(mode) {
        const dialog = $('#auth-dialog');
        if (!dialog) return;
        $$authTabs(dialog).forEach(tab => tab.setAttribute('aria-selected', String(tab.dataset.authMode === mode)));
        const host = $('#auth-form-host', dialog);
        const isLogin = mode === 'login';
        $('#auth-heading', dialog).textContent = isLogin ? 'Sign in to RideNow' : mode === 'passenger' ? 'Create your passenger account' : 'Apply to drive';
        if (isLogin) {
            host.innerHTML = `<form id="auth-form" class="form-stack"><label>Email address<input name="email" type="email" autocomplete="email" required /></label><label>Password<input name="password" type="password" autocomplete="current-password" required /></label><button class="button button-primary" type="submit">Sign in</button></form>`;
        } else if (mode === 'passenger') {
            host.innerHTML = `<form id="auth-form" class="form-stack"><label>Email address<input name="email" type="email" autocomplete="email" required /></label><label>Password<input name="password" type="password" minlength="8" autocomplete="new-password" required /></label><p class="form-note">After signup, sign in with the email and password you chose.</p><button class="button button-primary" type="submit">Create passenger account</button></form>`;
        } else {
            host.innerHTML = `<form id="auth-form" class="form-stack"><h3>Your details</h3><label>Full name<input name="fullName" autocomplete="name" required /></label><div class="form-grid"><label>Email<input name="email" type="email" autocomplete="email" required /></label><label>Phone<input name="phoneNumber" type="tel" autocomplete="tel" required /></label></div><label>Password<input name="password" type="password" minlength="8" autocomplete="new-password" required /></label><label>Driver license number<input name="licenseNumber" required /></label><h3>Vehicle details</h3><div class="form-grid"><label>Make<input name="make" placeholder="Toyota" required /></label><label>Model<input name="model" placeholder="Camry" required /></label><label>Color<input name="color" required /></label><label>License plate<input name="licensePlate" required /></label></div><label>Ride category<select name="vehicleCategory" required><option value="ECONOMY">Economy</option><option value="PREMIUM">Premium</option><option value="XL">XL</option></select></label><p class="form-note">Your driver and vehicle application will be reviewed by an administrator.</p><button class="button button-primary" type="submit">Submit driver and vehicle application</button></form>`;
        }
        $('#auth-form', host).addEventListener('submit', event => handleAuth(event, mode));
    }

    function $$authTabs(root) {
        return [...root.querySelectorAll('[data-auth-mode]')];
    }

    async function handleAuth(event, mode) {
        event.preventDefault();
        const form = event.currentTarget;
        const data = Object.fromEntries(new FormData(form).entries());
        const submit = $('button[type="submit"]', form);
        submit.disabled = true;
        try {
            if (mode === 'passenger') {
                await api('/passengers/register', {
                    method: 'POST',
                    body: JSON.stringify({email: data.email, password: data.password})
                });
                toast('Passenger account created. Sign in to continue.');
                renderAuth('login');
                return;
            }
            if (mode === 'driver') {
                await api('/drivers/register', {
                    method: 'POST',
                    body: JSON.stringify({
                        email: data.email,
                        password: data.password,
                        fullName: data.fullName,
                        phoneNumber: data.phoneNumber,
                        licenseNumber: data.licenseNumber,
                        vehicle: {
                            make: data.make,
                            model: data.model,
                            color: data.color,
                            licensePlate: data.licensePlate,
                            vehicleCategory: data.vehicleCategory
                        }
                    })
                });
                toast('Application sent. An admin must approve it before you can go online.');
                renderAuth('login');
                return;
            }
            const result = await api('/auth/login', {
                method: 'POST',
                body: JSON.stringify({email: data.email, password: data.password})
            });
            if (!result?.accessToken) throw new Error('The API did not return a login token.');
            setSession(result.accessToken, {email: data.email});
            const role = session.user.role;
            const destination = pageForRole(role);
            $('#auth-dialog').close();
            if (location.pathname !== destination) location.assign(destination); else location.reload();
        } catch (error) {
            toast(error.message || 'Could not complete that request.', true);
        } finally {
            submit.disabled = false;
        }
    }

    function openAuth(mode = 'login') {
        authDialog();
        renderAuth(mode);
        $('#auth-dialog').showModal();
    }

    function bindShell() {
        authDialog();
        document.addEventListener('click', event => {
            if (event.target.closest('[data-action="signin"]')) openAuth('login');
            if (event.target.closest('[data-action="register-passenger"]')) openAuth('passenger');
            if (event.target.closest('[data-action="register-driver"]')) openAuth('driver');
            if (event.target.closest('[data-action="signout"]')) signOut();
        });
        const user = session.user;
        document.querySelectorAll('[data-user-email]').forEach(el => el.textContent = user?.email || 'Guest');
        document.querySelectorAll('[data-user-role]').forEach(el => el.textContent = pretty(user?.role || 'GUEST'));
        document.querySelectorAll('[data-user-initial]').forEach(el => el.textContent = (user?.email || 'R').slice(0, 1).toUpperCase());
        document.querySelectorAll('[data-auth-only]').forEach(el => el.classList.toggle('hidden', !session.token));
        document.querySelectorAll('[data-guest-only]').forEach(el => el.classList.toggle('hidden', !!session.token));
    }

    function requireRole(role) {
        if (!session.token || session.user?.role !== role) {
            if (session.token && session.user?.role) location.replace(pageForRole(session.user.role));
            else location.replace('/');
            return false;
        }
        return true;
    }

    const formatDate = value => value ? new Date(value).toLocaleString(undefined, {
        dateStyle: 'medium',
        timeStyle: 'short'
    }) : '—';
    window.RideNow = {
        api,
        toast,
        money,
        pretty,
        escapeHtml,
        formatDate,
        session: () => session,
        pageForRole,
        setSession,
        signOut,
        openAuth,
        bindShell,
        requireRole,
        locationPermissionHelp,
        locationErrorMessage,
        getCurrentPosition
    };
    document.addEventListener('DOMContentLoaded', bindShell);
})();
