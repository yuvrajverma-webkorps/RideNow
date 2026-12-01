document.addEventListener('DOMContentLoaded', async () => {
    const R = window.RideNow;
    if (!R.requireRole('PASSENGER')) return;
    const $ = (selector, root = document) => root.querySelector(selector);
    const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];
    const locationHelp = $('#location-permission-help');
    if (locationHelp) locationHelp.textContent = R.locationPermissionHelp();
    const state = {
        map: null,
        mode: 'pickup',
        pickup: null,
        destination: null,
        pickupMarker: null,
        destinationMarker: null,
        driverMarker: null,
        activeMapRideId: null,
        routeLayer: null,
        route: null,
        category: 'ECONOMY',
        estimates: {},
        activeRide: null,
        editingRideId: null,
        timer: null,
        socket: null,
        passengerLocationWatch: null,
        lastPassengerLocationSent: 0,
        lastSearchAt: 0
    };
    const draftKey = 'ridenow.tripDraft.v1';
    const activeStatuses = new Set(['REQUESTED', 'MATCHING', 'DRIVER_ASSIGNED', 'ACCEPTED', 'DRIVER_ARRIVING', 'IN_PROGRESS']);
    const terminalStatuses = new Set(['COMPLETED', 'CANCELLED_BY_PASSENGER', 'CANCELLED_BY_DRIVER', 'NO_DRIVER_AVAILABLE']);
    const coordinates = point => `${point.lat.toFixed(5)}, ${point.lon.toFixed(5)}`;

    function saveTripDraft() {
        try {
            sessionStorage.setItem(draftKey, JSON.stringify({
                pickup: state.pickup,
                destination: state.destination,
                category: state.category,
                mode: state.mode
            }));
        } catch { /* The ride planner remains usable if browser storage is unavailable. */
        }
    }

    async function restoreTripDraft() {
        let draft;
        try {
            draft = JSON.parse(sessionStorage.getItem(draftKey) || 'null');
        } catch {
            return;
        }
        if (!draft || !state.map) return;
        const validPoint = point => point && Number.isFinite(Number(point.lat)) && Number.isFinite(Number(point.lon)) && Math.abs(Number(point.lat)) <= 90 && Math.abs(Number(point.lon)) <= 180;
        if (['ECONOMY', 'PREMIUM', 'XL'].includes(draft.category)) {
            state.category = draft.category;
            $$('.ride-option').forEach(button => button.classList.toggle('active', button.dataset.category === state.category));
        }
        setMapMode(draft.mode === 'destination' ? 'destination' : 'pickup');
        if (validPoint(draft.pickup)) await choosePoint(draft.pickup, 'pickup', draft.pickup.label || 'Saved pickup');
        if (validPoint(draft.destination)) await choosePoint(draft.destination, 'destination', draft.destination.label || 'Saved destination');
        if (validPoint(draft.pickup) && validPoint(draft.destination)) {
            state.map.fitBounds(L.latLngBounds([[Number(draft.pickup.lat), Number(draft.pickup.lon)], [Number(draft.destination.lat), Number(draft.destination.lon)]]).pad(.2), {maxZoom: 14});
            setTimeout(() => state.map.invalidateSize(), 80);
        } else if (validPoint(draft.pickup || draft.destination)) {
            const point = draft.pickup || draft.destination;
            state.map.setView([Number(point.lat), Number(point.lon)], 14);
            setTimeout(() => state.map.invalidateSize(), 80);
        }
    }

    const rideProgressCopy = status => ({
        REQUESTED: 'Ride requested. We’re finding an available driver.',
        MATCHING: 'We’re finding your driver.',
        DRIVER_ASSIGNED: 'A driver has been selected and is reviewing your ride.',
        ACCEPTED: 'Your driver accepted the ride and is coming to your pickup.',
        DRIVER_ARRIVING: 'Your driver is nearby and heading to your pickup.',
        IN_PROGRESS: 'Your trip is underway. Follow your driver on the map.',
        COMPLETED: 'Your trip is complete.',
        NO_DRIVER_AVAILABLE: 'No online driver with a recent location was found within 100 km. You can try again.'
    })[status] || R.pretty(status);

    function initMap() {
        if (!window.L) {
            R.toast('The map component did not load. Refresh RideNow and try again.', true);
            return;
        }
        state.map = L.map('world-map', {
            worldCopyJump: true,
            zoomControl: true,
            scrollWheelZoom: true
        }).setView([20, 0], 2);
        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 19,
            attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a>'
        }).addTo(state.map);
        state.map.on('click', event => choosePoint({
            lat: event.latlng.lat,
            lon: event.latlng.lng
        }, state.mode, 'Map location'));
        setTimeout(() => state.map.invalidateSize(), 80);
    }

    function setMapMode(mode) {
        state.mode = mode;
        $$('[data-map-mode]').forEach(button => button.setAttribute('aria-pressed', String(button.dataset.mapMode === mode)));
    }

    async function choosePoint(point, mode, label) {
        const markerIcon = L.divIcon({
            className: `ride-marker ${mode === 'pickup' ? 'ride-marker-pickup' : 'ride-marker-destination'}`,
            html: `<span>${mode === 'pickup' ? 'P' : 'D'}</span>`,
            iconSize: [34, 34],
            iconAnchor: [17, 17]
        });
        const old = mode === 'pickup' ? state.pickupMarker : state.destinationMarker;
        if (old) state.map.removeLayer(old);
        const marker = L.marker([point.lat, point.lon], {icon: markerIcon}).addTo(state.map).bindPopup(`${mode === 'pickup' ? 'Pickup' : 'Destination'} · ${R.escapeHtml(label)}`);
        if (mode === 'pickup') {
            state.pickup = {...point, label};
            state.pickupMarker = marker;
            $('#pickup-summary').textContent = label === 'Map location' ? `Map location · ${coordinates(point)}` : label;
            $('#pickup-query').value = label === 'Map location' ? '' : label;
        } else {
            state.destination = {...point, label};
            state.destinationMarker = marker;
            $('#destination-summary').textContent = label === 'Map location' ? `Map location · ${coordinates(point)}` : label;
            $('#destination-query').value = label === 'Map location' ? '' : label;
        }
        saveTripDraft();
        $('#map-place').textContent = label === 'Map location' ? coordinates(point) : label.split(',').slice(0, 2).join(',');
        if (state.pickup && state.destination) await updateRoute();
        updateRequestButton();
    }

    async function searchAddress(mode) {
        const input = $(`#${mode}-query`);
        const query = input.value.trim();
        if (query.length < 3) {
            R.toast('Enter at least 3 letters for the address search.', true);
            return;
        }
        const wait = 1100 - (Date.now() - state.lastSearchAt);
        if (wait > 0) await new Promise(resolve => setTimeout(resolve, wait));
        state.lastSearchAt = Date.now();
        const button = $(`[data-search="${mode}"]`);
        button.disabled = true;
        button.textContent = 'Searching…';
        try {
            const url = new URL('/map-api/search', location.origin);
            url.search = new URLSearchParams({format: 'jsonv2', limit: '1', q: query});
            const response = await fetch(url, {headers: {Accept: 'application/json'}});
            if (!response.ok) throw new Error(`Address search failed (${response.status}).`);
            const matches = await response.json();
            if (!matches.length) throw new Error('No matching address found. Try adding a city or country.');
            const match = matches[0];
            const point = {lat: Number(match.lat), lon: Number(match.lon)};
            state.map.setView([point.lat, point.lon], Math.max(14, state.map.getZoom()));
            await choosePoint(point, mode, match.display_name);
        } catch (error) {
            R.toast(error.message || 'Address search is unavailable.', true);
        } finally {
            button.disabled = false;
            button.textContent = 'Find';
        }
    }

    async function updateRoute() {
        $('#route-distance').textContent = '…';
        $('#route-duration').textContent = '…';
        $('#selected-fare').textContent = '…';
        state.route = null;
        state.estimates = {};
        if (state.routeLayer) state.map.removeLayer(state.routeLayer);
        if (!state.pickup || !state.destination) return;
        const from = state.pickup;
        const to = state.destination;
        const url = `/map-api/route/driving/${from.lon},${from.lat}%3B${to.lon},${to.lat}?overview=full&geometries=geojson`;
        try {
            const response = await fetch(url);
            if (!response.ok) throw new Error('Route service is not responding.');
            const data = await response.json();
            if (data.code !== 'Ok' || !data.routes?.length) throw new Error('No driving route is available for those locations.');
            state.route = data.routes[0];
            state.routeLayer = L.geoJSON(state.route.geometry, {
                style: {
                    color: '#20251f',
                    weight: 5,
                    opacity: .86
                }
            }).addTo(state.map);
            const bounds = L.latLngBounds([[from.lat, from.lon], [to.lat, to.lon]]);
            state.map.fitBounds(bounds.pad(.2), {maxZoom: 14});
            $('#route-distance').textContent = `${(state.route.distance / 1000).toFixed(1)} km`;
            $('#route-duration').textContent = `${Math.max(1, Math.round(state.route.duration / 60))} min`;
            $('#map-place').textContent = `${from.label || 'Pickup'} → ${to.label || 'Destination'}`;
            await loadEstimates();
        } catch (error) {
            $('#route-distance').textContent = '—';
            $('#route-duration').textContent = '—';
            R.toast(`${error.message} Try another location or retry later.`, true);
        }
        updateRequestButton();
    }

    async function loadEstimates() {
        if (!state.route) return;
        const distance = Math.max(.1, state.route.distance / 1000);
        const duration = Math.max(1, Math.round(state.route.duration / 60));
        const categories = ['ECONOMY', 'PREMIUM', 'XL'];
        const results = await Promise.allSettled(categories.map(vehicleCategory => R.api('/fares/estimate', {
            method: 'POST',
            body: JSON.stringify({
                distanceInKm: Number(distance.toFixed(2)),
                durationInMinutes: duration,
                vehicleCategory
            })
        })));
        results.forEach((result, index) => {
            if (result.status === 'fulfilled') state.estimates[categories[index]] = result.value;
            const price = $(`#price-${categories[index].toLowerCase()}`);
            price.textContent = result.status === 'fulfilled' ? R.money(result.value.estimatedFare) : '—';
        });
        $('#selected-fare').textContent = state.estimates[state.category] ? R.money(state.estimates[state.category].estimatedFare) : '—';
        if (!Object.keys(state.estimates).length) R.toast('Could not load fare estimates from the API.', true);
        updateRequestButton();
    }

    function updateRequestButton() {
        const ready = !!state.pickup && !!state.destination && !!state.route && !!state.estimates[state.category];
        $('#request-ride').disabled = !ready;
        $('#request-ride').innerHTML = ready ? `${state.editingRideId ? 'Save ride changes' : 'Request this ride'} <span aria-hidden="true">↗</span>` : 'Choose pickup and destination';
        $('#selected-fare').textContent = state.estimates[state.category] ? R.money(state.estimates[state.category].estimatedFare) : '—';
    }

    async function requestRide() {
        if (!state.route || !state.pickup || !state.destination) return;
        const button = $('#request-ride');
        button.disabled = true;
        button.textContent = 'Requesting…';
        try {
            const payload = {
                pickupAddress: state.pickup.label || `Map location (${coordinates(state.pickup)})`,
                pickupLatitude: state.pickup.lat,
                pickupLongitude: state.pickup.lon,
                destinationAddress: state.destination.label || `Map location (${coordinates(state.destination)})`,
                destinationLatitude: state.destination.lat,
                destinationLongitude: state.destination.lon,
                estimatedDistanceKm: Number(Math.max(.1, state.route.distance / 1000).toFixed(2)),
                estimatedDurationMinutes: Math.max(1, Math.round(state.route.duration / 60)),
                vehicleCategory: state.category
            };
            const editingRideId = state.editingRideId;
            const idempotencyKey = window.crypto?.randomUUID ? crypto.randomUUID() : `${Date.now()}-${Math.random().toString(36).slice(2)}`;
            const ride = editingRideId
                ? await R.api(`/rides/${editingRideId}`, {method: 'PATCH', body: JSON.stringify(payload)})
                : await R.api('/rides', {
                    method: 'POST',
                    headers: {'Idempotency-Key': idempotencyKey},
                    body: JSON.stringify(payload)
                });
            if (!ride?.rideId || !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(ride.rideId)) {
                throw new Error('Ride was not saved correctly because the server did not return a valid ride ID. Please rebuild and restart the backend, then try again.');
            }
            state.editingRideId = null;
            try {
                sessionStorage.removeItem(draftKey);
            } catch { /* Ignore unavailable storage. */
            }
            state.activeRide = ride;
            renderActiveRide(ride);
            const offer = await R.api(`/matching/rides/${ride.rideId}/offers`, {method: 'POST'});
            if (!offer) R.toast('Your ride is saved, but no online driver with a recent location was found within 100 km.');
            else R.toast('Ride requested. We are finding your driver.');
            await refreshRide();
            startRideUpdates();
            connectRideSocket();
            await loadRideHistory();
        } catch (error) {
            R.toast(error.message || 'Ride could not be requested.', true);
        } finally {
            updateRequestButton();
        }
    }

    function renderActiveRide(ride) {
        const card = $('#active-trip');
        if (!ride) {
            card.classList.add('hidden');
            card.innerHTML = '';
            return;
        }
        const status = R.pretty(ride.status);
        const terminal = terminalStatuses.has(ride.status);
        card.classList.remove('hidden');
        card.innerHTML = `<div class="card-heading"><div><p class="eyebrow">${terminal ? 'TRIP UPDATE' : 'YOUR ACTIVE TRIP'}</p><h2>${R.escapeHtml(rideProgressCopy(ride.status))}</h2></div><span class="status-chip">${R.escapeHtml(status)}</span></div><div class="trip-route-summary"><span><i class="pin-dot pickup-dot"></i>${R.escapeHtml(ride.pickupAddress)}</span><span><i class="pin-dot destination-dot"></i>${R.escapeHtml(ride.destinationAddress)}</span></div><div class="trip-stats"><span><b>${R.money(ride.estimatedFare)}</b><small>Estimated fare</small></span><span><b>${Number(ride.estimatedDistanceKm).toFixed(1)} km</b><small>Road distance</small></span><span><b>${R.escapeHtml(ride.vehicleCategory)}</b><small>Ride type</small></span></div><div class="inline-actions"><button class="button button-outline" id="refresh-active-ride">Refresh trip</button>${!terminal ? '<button class="button button-danger" id="cancel-active-ride">Cancel ride</button>' : ''}${!terminal ? `<button class="button ${state.passengerLocationWatch === null ? 'button-lime' : 'button-outline'}" id="toggle-passenger-location">${state.passengerLocationWatch === null ? 'Share my live location' : 'Stop sharing location'}</button>` : ''}${ride.status === 'NO_DRIVER_AVAILABLE' ? '<button class="button button-lime" id="retry-matching">Try finding a driver again</button>' : ''}</div><p class="micro-copy">Ride ID ${R.escapeHtml(ride.rideId)}. Your live location is shared with the assigned driver only after you choose to share it.</p>`;
        $('#refresh-active-ride', card).addEventListener('click', refreshRide);
        $('#cancel-active-ride', card)?.addEventListener('click', cancelRide);
        $('#retry-matching', card)?.addEventListener('click', retryMatching);
        $('#toggle-passenger-location', card)?.addEventListener('click', () => state.passengerLocationWatch === null ? startPassengerLocationSharing() : stopPassengerLocationSharing(false));
    }

    function getCurrentPosition() {
        return R.getCurrentPosition();
    }

    async function sendPassengerLocation(position, force = false) {
        const now = Date.now();
        if (!state.activeRide?.rideId || (!force && now - state.lastPassengerLocationSent < 5000)) return;
        await R.api(`/rides/${state.activeRide.rideId}/passenger-location`, {
            method: 'PUT',
            body: JSON.stringify({latitude: position.coords.latitude, longitude: position.coords.longitude})
        });
        state.lastPassengerLocationSent = now;
    }

    async function startPassengerLocationSharing() {
        if (!state.activeRide || state.passengerLocationWatch !== null) return;
        try {
            const position = await getCurrentPosition();
            await sendPassengerLocation(position, true);
            state.passengerLocationWatch = navigator.geolocation.watchPosition(
                current => sendPassengerLocation(current).catch(error => R.toast(error.message, true)),
                error => {
                    const message = R.locationErrorMessage(error);
                    if (locationHelp) locationHelp.textContent = message;
                    R.toast(message, true);
                },
                {enableHighAccuracy: true, maximumAge: 5000, timeout: 15000}
            );
            renderActiveRide(state.activeRide);
            if (locationHelp) locationHelp.textContent = 'Your live location is shared with the assigned driver for this ride.';
            R.toast('Your live location is now shared with your assigned driver.');
        } catch (error) {
            if (locationHelp) locationHelp.textContent = error.message;
            R.toast(error.message, true);
        }
    }

    async function stopPassengerLocationSharing(automatic = false) {
        if (state.passengerLocationWatch !== null && navigator.geolocation) navigator.geolocation.clearWatch(state.passengerLocationWatch);
        state.passengerLocationWatch = null;
        if (state.activeRide?.rideId) await R.api(`/rides/${state.activeRide.rideId}/passenger-location`, {method: 'DELETE'}).catch(() => {
        });
        if (!automatic) {
            renderActiveRide(state.activeRide);
            R.toast('Live location sharing stopped.');
        }
    }

    async function retryMatching() {
        if (!state.activeRide) return;
        try {
            const offer = await R.api(`/matching/rides/${state.activeRide.rideId}/offers`, {method: 'POST'});
            if (offer) {
                R.toast('A driver offer was sent.');
                await refreshRide();
                startRideUpdates();
                connectRideSocket();
            } else R.toast('No online driver with a recent location was found within 100 km. Try again in a moment.');
        } catch (error) {
            R.toast(error.message, true);
        }
    }

    async function refreshRide() {
        if (!state.activeRide?.rideId) return;
        try {
            state.activeRide = await R.api(`/rides/${state.activeRide.rideId}`);
            renderActiveRide(state.activeRide);
            renderPassengerRideMap(state.activeRide);
            await refreshDriverMarker();
            if (terminalStatuses.has(state.activeRide.status)) {
                clearInterval(state.timer);
                state.timer = null;
                if (state.driverMarker) {
                    state.map.removeLayer(state.driverMarker);
                    state.driverMarker = null;
                }
                if (state.passengerLocationWatch !== null) await stopPassengerLocationSharing(true);
            }
        } catch (error) {
            if (!String(error.message).includes('404')) R.toast(error.message, true);
        }
    }

    function startRideUpdates() {
        clearInterval(state.timer);
        state.timer = setInterval(refreshRide, 5000);
    }

    function connectRideSocket() {
        if (!state.activeRide?.rideId || !R.session().token || !window.WebSocket) return;
        try {
            if (state.socket) state.socket.close();
            const scheme = location.protocol === 'https:' ? 'wss:' : 'ws:';
            const socket = new WebSocket(`${scheme}//${location.host}/ws/websocket`);
            state.socket = socket;
            socket.onopen = () => socket.send(`CONNECT\naccept-version:1.2\nhost:${location.host}\nAuthorization:Bearer ${R.session().token}\n\n\0`);
            socket.onmessage = event => {
                const frame = String(event.data);
                const bodyStart = frame.indexOf('\n\n');
                if (frame.startsWith('CONNECTED')) socket.send(`SUBSCRIBE\nid:ridenow-${state.activeRide.rideId}\ndestination:/user/queue/rides/${state.activeRide.rideId}\nack:auto\n\n\0`);
                else if (bodyStart >= 0) {
                    try {
                        const message = JSON.parse(frame.slice(bodyStart + 2).replace(/\0$/, ''));
                        if (message.rideId === state.activeRide?.rideId) refreshRide();
                    } catch { /* Ignore non-JSON broker frames. */
                    }
                }
            };
            socket.onerror = () => { /* Regular REST polling is the fallback. */
            };
        } catch { /* Regular REST polling is the fallback. */
        }
    }

    async function cancelRide() {
        if (!state.activeRide || !confirm('Cancel this ride?')) return;
        try {
            await R.api(`/rides/${state.activeRide.rideId}/cancel`, {method: 'PATCH'});
            await refreshRide();
            R.toast('Ride cancelled.');
        } catch (error) {
            R.toast(error.message, true);
        }
    }

    async function refreshDriverMarker() {
        if (!state.activeRide?.driverId || !['ACCEPTED', 'DRIVER_ARRIVING', 'IN_PROGRESS'].includes(state.activeRide.status)) return;
        try {
            const position = await R.api(`/rides/${state.activeRide.rideId}/driver-location`);
            if (!position || !window.L) return;
            if (!state.driverMarker) state.driverMarker = L.marker([position.latitude, position.longitude], {
                title: 'Driver location',
                icon: L.divIcon({
                    className: 'driver-map-marker',
                    html: '<span>🚘</span>',
                    iconSize: [38, 38],
                    iconAnchor: [19, 19]
                })
            }).addTo(state.map);
            else state.driverMarker.setLatLng([position.latitude, position.longitude]);
            $('#map-place').textContent = rideProgressCopy(state.activeRide.status);
            state.map.setView([position.latitude, position.longitude], Math.max(14, state.map.getZoom()), {animate: true});
        } catch { /* location can be temporarily unavailable or stale */
        }
    }

    function renderPassengerRideMap(ride) {
        if (!ride || !state.map || !window.L) return;
        const pickupIcon = L.divIcon({
            className: 'ride-marker ride-marker-pickup',
            html: '<span>P</span>',
            iconSize: [34, 34],
            iconAnchor: [17, 17]
        });
        const destinationIcon = L.divIcon({
            className: 'ride-marker ride-marker-destination',
            html: '<span>D</span>',
            iconSize: [34, 34],
            iconAnchor: [17, 17]
        });
        const pickup = [Number(ride.pickupLatitude), Number(ride.pickupLongitude)];
        const destination = [Number(ride.destinationLatitude), Number(ride.destinationLongitude)];
        if (state.pickupMarker) state.pickupMarker.setLatLng(pickup);
        else state.pickupMarker = L.marker(pickup, {icon: pickupIcon, title: 'Pickup'}).addTo(state.map);
        if (state.destinationMarker) state.destinationMarker.setLatLng(destination);
        else state.destinationMarker = L.marker(destination, {
            icon: destinationIcon,
            title: 'Destination'
        }).addTo(state.map);
        if (state.activeMapRideId !== ride.rideId) {
            state.activeMapRideId = ride.rideId;
            state.map.fitBounds(L.latLngBounds(pickup, destination).pad(.2), {maxZoom: 14});
        }
        if (['ACCEPTED', 'DRIVER_ARRIVING', 'IN_PROGRESS'].includes(ride.status)) $('#map-place').textContent = rideProgressCopy(ride.status);
    }

    async function loadRideHistory() {
        const list = $('#ride-history');
        try {
            const page = await R.api('/rides?page=0&size=50');
            const rides = page.content || [];
            if (!rides.length) {
                list.innerHTML = '<p class="empty-copy">No rides yet. Your trips will appear here.</p>';
                return;
            }
            if (!state.activeRide) {
                const active = rides.find(ride => activeStatuses.has(ride.status));
                if (active) {
                    state.activeRide = active;
                    renderActiveRide(active);
                    renderPassengerRideMap(active);
                    startRideUpdates();
                    connectRideSocket();
                    refreshRide();
                }
            }
            list.innerHTML = rides.map(ride => {
                const canEdit = ['REQUESTED', 'NO_DRIVER_AVAILABLE'].includes(ride.status);
                const canHide = ['COMPLETED', 'CANCELLED_BY_PASSENGER', 'CANCELLED_BY_DRIVER', 'NO_DRIVER_AVAILABLE'].includes(ride.status);
                return `<article class="history-row"><span class="history-icon">${ride.status === 'COMPLETED' ? '✓' : '↗'}</span><span class="history-copy"><b>${R.escapeHtml(ride.pickupAddress)} → ${R.escapeHtml(ride.destinationAddress)}</b><small>${R.escapeHtml(R.pretty(ride.status))} · ${R.formatDate(ride.createdAt)}</small></span><strong>${R.money(ride.estimatedFare)}</strong><div class="history-actions"><button class="text-link history-details" data-ride-id="${R.escapeHtml(ride.rideId)}">Details</button>${canEdit ? `<button class="text-link history-edit" data-ride-id="${R.escapeHtml(ride.rideId)}">Edit request</button>` : ''}${canHide ? `<button class="text-link history-hide" data-ride-id="${R.escapeHtml(ride.rideId)}">Remove from history</button>` : ''}</div></article>`;
            }).join('');
            $$('.history-details', list).forEach(button => button.addEventListener('click', () => showRideDetails(button.dataset.rideId)));
            $$('.history-edit', list).forEach(button => button.addEventListener('click', () => editRideRequest(button.dataset.rideId)));
            $$('.history-hide', list).forEach(button => button.addEventListener('click', () => removeRideFromHistory(button.dataset.rideId)));
        } catch (error) {
            list.innerHTML = `<p class="empty-copy">${R.escapeHtml(error.message)}</p>`;
        }
    }

    async function editRideRequest(rideId) {
        try {
            const ride = await R.api(`/rides/${rideId}`);
            if (!['REQUESTED', 'NO_DRIVER_AVAILABLE'].includes(ride.status)) throw new Error('This ride can only be edited before a driver is assigned.');
            state.editingRideId = rideId;
            state.pickup = null;
            state.destination = null;
            if (state.pickupMarker) state.map.removeLayer(state.pickupMarker);
            if (state.destinationMarker) state.map.removeLayer(state.destinationMarker);
            if (state.routeLayer) state.map.removeLayer(state.routeLayer);
            state.pickupMarker = null;
            state.destinationMarker = null;
            state.routeLayer = null;
            state.route = null;
            state.estimates = {};
            state.category = ride.vehicleCategory;
            $$('.ride-option').forEach(button => button.classList.toggle('active', button.dataset.category === state.category));
            setMapMode('pickup');
            await choosePoint({
                lat: Number(ride.pickupLatitude),
                lon: Number(ride.pickupLongitude)
            }, 'pickup', ride.pickupAddress);
            await choosePoint({
                lat: Number(ride.destinationLatitude),
                lon: Number(ride.destinationLongitude)
            }, 'destination', ride.destinationAddress);
            state.map.setView([Number(ride.pickupLatitude), Number(ride.pickupLongitude)], 14);
            updateRequestButton();
            $('#request-ride').scrollIntoView({behavior: 'smooth', block: 'center'});
            R.toast('Update the pickup or destination on the map, then save your changes.');
        } catch (error) {
            R.toast(error.message, true);
        }
    }

    async function removeRideFromHistory(rideId) {
        if (!confirm('Remove this finished or unavailable ride from your history?')) return;
        try {
            await R.api(`/rides/${rideId}/history`, {method: 'DELETE'});
            R.toast('Ride removed from your history.');
            await loadRideHistory();
        } catch (error) {
            R.toast(error.message, true);
        }
    }

    async function showRideDetails(rideId) {
        try {
            const [ride, history] = await Promise.all([R.api(`/rides/${rideId}`), R.api(`/rides/${rideId}/history`)]);
            const dialog = document.createElement('dialog');
            dialog.className = 'detail-dialog';
            dialog.innerHTML = `<form method="dialog" class="dialog-close-row"><button class="icon-button" aria-label="Close trip details">×</button></form><p class="eyebrow">TRIP DETAILS</p><h2>${R.escapeHtml(R.pretty(ride.status))}</h2><p>${R.escapeHtml(ride.pickupAddress)} → ${R.escapeHtml(ride.destinationAddress)}</p><div class="trip-stats"><span><b>${R.money(ride.estimatedFare)}</b><small>Fare</small></span><span><b>${Number(ride.estimatedDistanceKm).toFixed(1)} km</b><small>Distance</small></span><span><b>${R.escapeHtml(ride.vehicleCategory)}</b><small>Category</small></span></div><h3>Trip updates</h3><ol class="timeline">${history.map(item => `<li><b>${R.escapeHtml(R.pretty(item.newStatus))}</b><small>${R.formatDate(item.changedAt)}</small></li>`).join('')}</ol>`;
            document.body.append(dialog);
            dialog.addEventListener('close', () => dialog.remove());
            dialog.showModal();
        } catch (error) {
            R.toast(error.message, true);
        }
    }

    async function loadProfile() {
        try {
            const profile = await R.api('/users/me');
            const form = $('#profile-form');
            form.elements.fullName.value = profile.fullName || '';
            form.elements.phoneNumber.value = profile.phoneNumber || '';
            document.querySelectorAll('[data-user-email]').forEach(node => node.textContent = profile.fullName || profile.email);
        } catch (error) {
            R.toast(error.message, true);
        }
    }

    async function saveProfile(event) {
        event.preventDefault();
        const form = event.currentTarget;
        const button = $('button[type="submit"]', form);
        button.disabled = true;
        try {
            const updated = await R.api('/users/me', {
                method: 'PATCH',
                body: JSON.stringify({
                    fullName: form.elements.fullName.value.trim(),
                    phoneNumber: form.elements.phoneNumber.value.trim()
                })
            });
            document.querySelectorAll('[data-user-email]').forEach(node => node.textContent = updated.fullName || updated.email);
            R.toast('Profile saved.');
        } catch (error) {
            R.toast(error.message, true);
        } finally {
            button.disabled = false;
        }
    }

    async function showNearby() {
        if (!state.pickup) {
            R.toast('Choose a pickup point first.', true);
            return;
        }
        try {
            const params = new URLSearchParams({
                latitude: state.pickup.lat,
                longitude: state.pickup.lon,
                radiusKm: '5'
            });
            const drivers = await R.api(`/matching/nearby?${params}`);
            $('#nearby-drivers').innerHTML = drivers.length ? drivers.map(driver => `<p class="nearby-row">${Number(driver.distanceInKm).toFixed(1)} km away <span>Available</span></p>`).join('') : '<p class="empty-copy">No nearby drivers are online right now.</p>';
            $('#nearby-panel').classList.remove('hidden');
        } catch (error) {
            R.toast(error.message, true);
        }
    }

    initMap();
    $$('[data-map-mode]').forEach(button => button.addEventListener('click', () => setMapMode(button.dataset.mapMode)));
    $$('.search-address').forEach(button => button.addEventListener('click', () => searchAddress(button.dataset.search)));
    ['pickup-query', 'destination-query'].forEach(id => $(`#${id}`).addEventListener('keydown', event => {
        if (event.key === 'Enter') {
            event.preventDefault();
            searchAddress(id.startsWith('pickup') ? 'pickup' : 'destination');
        }
    }));
    $$('.ride-option').forEach(button => button.addEventListener('click', () => {
        state.category = button.dataset.category;
        $$('.ride-option').forEach(item => item.classList.toggle('active', item === button));
        updateRequestButton();
    }));
    $('#request-ride').addEventListener('click', requestRide);
    $('#swap-locations').addEventListener('click', async () => {
        if (!state.destination) return;
        const old = state.pickup;
        const next = state.destination;
        state.pickupMarker && state.map.removeLayer(state.pickupMarker);
        state.destinationMarker && state.map.removeLayer(state.destinationMarker);
        state.pickup = null;
        state.destination = null;
        await choosePoint(next, 'pickup', next.label);
        await choosePoint(old, 'destination', old.label);
    });
    $('#use-my-location').addEventListener('click', async () => {
        try {
            const position = await getCurrentPosition();
            const point = {lat: position.coords.latitude, lon: position.coords.longitude};
            state.map.setView([point.lat, point.lon], 15);
            await choosePoint(point, state.mode, 'My current location');
            if (locationHelp) locationHelp.textContent = 'Your browser location is ready. Choose Use my location again whenever you want to move the map to your current position.';
        } catch (error) {
            if (locationHelp) locationHelp.textContent = error.message;
            R.toast(error.message, true);
        }
    });
    $('#map-home').addEventListener('click', () => state.map.setView([20, 0], 2));
    $('#refresh-trips').addEventListener('click', loadRideHistory);
    $('#profile-form').addEventListener('submit', saveProfile);
    const nearbyButton = $('#show-nearby');
    if (nearbyButton) nearbyButton.addEventListener('click', showNearby);
    await restoreTripDraft();
    await Promise.all([loadProfile(), loadRideHistory()]);
    window.addEventListener('beforeunload', () => {
        state.socket?.close();
        if (state.passengerLocationWatch !== null && navigator.geolocation) navigator.geolocation.clearWatch(state.passengerLocationWatch);
    });
});
