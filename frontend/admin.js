document.addEventListener('DOMContentLoaded', () => {
    const R = window.RideNow;
    if (!R.requireRole('ADMIN')) return;
    const $ = (selector, root = document) => root.querySelector(selector);
    const state = {usersPage: 0, ridesPage: 0, pageSize: 20};

    async function loadPendingDrivers() {
        const list = $('#pending-drivers');
        list.innerHTML = '<p class="empty-copy">Loading applications…</p>';
        try {
            const drivers = await R.api('/admin/drivers/pending');
            $('#metric-pending').textContent = drivers.length;
            list.innerHTML = drivers.length ? drivers.map(driver => `<article class="review-card"><div class="review-top"><div><h3>${R.escapeHtml(driver.fullName)}</h3><p>${R.escapeHtml(driver.email)}</p></div><span class="status-chip">${R.escapeHtml(R.pretty(driver.verificationStatus))}</span></div><div class="review-details"><span><small>Phone</small><b>${R.escapeHtml(driver.phoneNumber || 'Not given')}</b></span><span><small>Driver license</small><b>${R.escapeHtml(driver.licenseNumber)}</b></span><span><small>Applied</small><b>${R.formatDate(driver.createdAt)}</b></span><span><small>Account ID</small><b>${R.escapeHtml(String(driver.driverId).slice(0, 8))}…</b></span></div><div class="inline-actions"><button class="button button-lime" data-review="APPROVED" data-id="${R.escapeHtml(driver.driverId)}">Approve driver</button><button class="button button-danger" data-review="REJECTED" data-id="${R.escapeHtml(driver.driverId)}">Reject application</button></div></article>`).join('') : '<div class="empty-panel"><span>✓</span><h3>All caught up</h3><p>There are no driver applications waiting for review.</p></div>';
            list.querySelectorAll('[data-review]').forEach(button => button.addEventListener('click', () => reviewDriver(button)));
        } catch (error) {
            $('#metric-pending').textContent = '—';
            list.innerHTML = `<p class="empty-copy">${R.escapeHtml(error.message)}</p>`;
        }
    }

    async function reviewDriver(button) {
        const status = button.dataset.review;
        if (status === 'REJECTED' && !confirm('Reject this driver application?')) return;
        button.disabled = true;
        try {
            await R.api(`/admin/drivers/${button.dataset.id}/verification`, {
                method: 'PATCH',
                body: JSON.stringify({status})
            });
            R.toast(status === 'APPROVED' ? 'Driver approved.' : 'Driver application rejected.');
            await loadPendingDrivers();
        } catch (error) {
            R.toast(error.message, true);
            button.disabled = false;
        }
    }

    async function loadPage(kind) {
        const pageNumber = state[`${kind}Page`];
        const host = $(`#${kind}-list`);
        host.innerHTML = '<p class="empty-copy">Loading…</p>';
        try {
            const page = await R.api(`/admin/${kind}?page=${pageNumber}&size=${state.pageSize}`);
            const metricId = kind === 'users' ? '#metric-users' : '#metric-rides';
            $(metricId).textContent = page.totalElements ?? page.content?.length ?? 0;
            $(`#${kind}-page`).textContent = `Page ${Number(page.number ?? pageNumber) + 1} of ${Math.max(1, Number(page.totalPages || 1))}`;
            const rows = page.content || [];
            if (!rows.length) {
                host.innerHTML = '<p class="empty-copy">Nothing to show yet.</p>';
                return;
            }
            host.innerHTML = kind === 'users' ? rows.map(user => `<article class="data-row"><span class="avatar">${R.escapeHtml((user.fullName || user.email || '?').slice(0, 1).toUpperCase())}</span><div class="data-main"><b>${R.escapeHtml(user.fullName || 'Name not added')}</b><small>${R.escapeHtml(user.email)}</small><small>${R.escapeHtml(user.phoneNumber || 'No phone number')}</small></div><div class="data-meta"><span class="status-chip">${R.escapeHtml(R.pretty(user.role))}</span><small>${R.escapeHtml(R.pretty(user.accountStatus))}</small><small>${R.formatDate(user.createdAt)}</small></div></article>`).join('') : rows.map(ride => `<article class="data-row ride-data-row"><span class="ride-list-icon">↗</span><div class="data-main"><b>${R.escapeHtml(R.pretty(ride.status))}</b><small>Ride ${R.escapeHtml(String(ride.rideId).slice(0, 8))} · Passenger ${R.escapeHtml(String(ride.passengerId).slice(0, 8))}</small><small>${ride.driverId ? `Driver ${R.escapeHtml(String(ride.driverId).slice(0, 8))}` : 'No driver assigned'} · ${R.formatDate(ride.createdAt)}</small></div><div class="data-meta"><b>${R.money(ride.estimatedFare)}</b></div></article>`).join('');
            const last = Math.max(0, Number(page.totalPages || 1) - 1);
            document.querySelectorAll(`[data-page="${kind}"]`).forEach(button => {
                button.disabled = button.dataset.direction === '-1' ? pageNumber <= 0 : pageNumber >= last;
            });
        } catch (error) {
            host.innerHTML = `<p class="empty-copy">${R.escapeHtml(error.message)}</p>`;
        }
    }

    async function refreshAll() {
        $('#refresh-admin').disabled = true;
        try {
            const [welcome, health] = await Promise.all([R.api('/welcome'), fetch('/actuator/health').then(response => response.ok ? response.json() : Promise.reject(new Error('Health check failed')))]);
            $('#admin-api-status').textContent = health.status === 'UP' ? 'All services online' : 'Service needs attention';
            $('#admin-api-message').textContent = welcome;
        } catch (error) {
            $('#admin-api-status').textContent = 'API unavailable';
            $('#admin-api-message').textContent = error.message;
        }
        await Promise.all([loadPendingDrivers(), loadPage('users'), loadPage('rides')]);
        $('#refresh-admin').disabled = false;
    }

    document.querySelectorAll('[data-page]').forEach(button => button.addEventListener('click', () => {
        const kind = button.dataset.page;
        const max = kind === 'users' ? state.usersPage : state.ridesPage;
        state[`${kind}Page`] = Math.max(0, max + Number(button.dataset.direction));
        loadPage(kind);
    }));
    $('#refresh-admin').addEventListener('click', refreshAll);
    refreshAll();
});
