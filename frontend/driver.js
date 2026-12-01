document.addEventListener('DOMContentLoaded', () => {
    const R = window.RideNow;
    if (!R.requireRole('DRIVER')) return;
    const $ = (selector, root = document) => root.querySelector(selector);
    const state = {
        availability: 'OFFLINE',
        watchId: null,
        locationHeartbeat: null,
        locationWarningShown: false,
        lastLocationSent: 0,
        poll: null,
        activeRide: null,
        pendingOffers: [],
        previewRide: null,
        approved: false,
        map: null,
        mapRideId: null,
        pickupMarker: null,
        destinationMarker: null,
        driverMarker: null,
        passengerMarker: null
    };

    const locationHelp = $('#location-permission-help');
    if (locationHelp) locationHelp.textContent = R.locationPermissionHelp();

    function initTripMap() {
        if (state.map) return;
        if (!window.L) {
            $('#driver-map-message').textContent = 'The map component could not start. Refresh the page; if this keeps happening, check that the RideNow frontend files loaded.';
            return;
        }
        state.map = L.map('driver-trip-map', {worldCopyJump: true, zoomControl: true}).setView([20, 0], 2);
        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 19,
            attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a>'
        }).addTo(state.map);
    }

    function tripMarker(lat, lon, label, kind) {
        const icon = L.divIcon({
            className: `ride-marker ${kind}`,
            html: `<span>${kind === 'ride-marker-pickup' ? 'P' : kind === 'ride-marker-destination' ? 'D' : kind === 'ride-marker-passenger' ? 'R' : '🚘'}</span>`,
            iconSize: [34, 34],
            iconAnchor: [17, 17]
        });
        return L.marker([Number(lat), Number(lon)], {icon}).bindPopup(label);
    }

    function putMarker(name, lat, lon, label, kind) {
        if (!state.map || !Number.isFinite(Number(lat)) || !Number.isFinite(Number(lon))) return;
        const previous = state[name];
        if (previous) state.map.removeLayer(previous);
        state[name] = tripMarker(lat, lon, label, kind).addTo(state.map);
    }

    async function refreshPassengerLocation(ride) {
        const status = $('#passenger-location-status');
        const message = $('#driver-map-message');
        if (ride.status === 'DRIVER_ASSIGNED') {
            status.textContent = 'RIDE OFFER';
            message.textContent = 'A passenger requested this ride. Review the pickup and accept the offer below to start the trip.';
            return;
        }
        try {
            const point = await R.api(`/drivers/rides/${ride.rideId}/passenger-location`);
            if (!point) {
                if (state.passengerMarker) state.map?.removeLayer(state.passengerMarker);
                state.passengerMarker = null;
                status.textContent = 'WAITING FOR SHARE';
                message.textContent = 'The passenger’s live position appears after they choose Share my live location. Pickup and destination remain visible.';
                return;
            }
            putMarker('passengerMarker', point.latitude, point.longitude, 'Passenger live location', 'ride-marker-passenger');
            state.map.setView([Number(point.latitude), Number(point.longitude)], Math.max(14, state.map.getZoom()), {animate: true});
            status.textContent = 'PASSENGER SHARING';
            message.textContent = 'The passenger’s shared live position is shown on this map. It refreshes while your trip is active.';
        } catch (error) {
            if (error.status === 204 || error.status === 404) {
                if (state.passengerMarker) state.map?.removeLayer(state.passengerMarker);
                state.passengerMarker = null;
                status.textContent = 'WAITING FOR SHARE';
                message.textContent = 'The passenger’s live position appears after they choose Share my live location. Pickup and destination remain visible.';
            }
        }
    }

    function renderTripMap(ride) {
        const card = $('#driver-map-card');
        if (!ride) {
            if (state.previewRide) return;
            card.classList.remove('hidden');
            $('#passenger-location-status').textContent = state.availability === 'AVAILABLE' ? 'ONLINE · WAITING' : 'OFFLINE';
            $('#driver-map-message').textContent = state.availability === 'AVAILABLE'
                ? 'You are online. New passenger pickup points will appear here when a ride request arrives.'
                : 'Your map is ready. Go online to receive ride offers; pickup and route details will appear here.';
            return;
        }
        state.previewRide = null;
        card.classList.remove('hidden');
        initTripMap();
        if (!state.map) {
            $('#driver-map-message').textContent = 'Map could not load. Check your internet connection.';
            return;
        }
        const newRide = state.mapRideId !== ride.rideId;
        state.mapRideId = ride.rideId;
        putMarker('pickupMarker', ride.pickupLatitude, ride.pickupLongitude, `Pickup · ${ride.pickupAddress}`, 'ride-marker-pickup');
        putMarker('destinationMarker', ride.destinationLatitude, ride.destinationLongitude, `Destination · ${ride.destinationAddress}`, 'ride-marker-destination');
        if (newRide) {
            const bounds = L.latLngBounds([[Number(ride.pickupLatitude), Number(ride.pickupLongitude)], [Number(ride.destinationLatitude), Number(ride.destinationLongitude)]]);
            state.map.fitBounds(bounds.pad(.2), {maxZoom: 14});
            setTimeout(() => state.map.invalidateSize(), 50);
        }
        refreshPassengerLocation(ride);
    }

    function renderOfferMap(ride) {
        const card = $('#driver-map-card');
        state.previewRide = ride;
        card.classList.remove('hidden');
        initTripMap();
        if (!state.map) return;
        state.mapRideId = `offer:${ride.rideId}`;
        putMarker('pickupMarker', ride.pickupLatitude, ride.pickupLongitude, `Passenger pickup · ${ride.pickupAddress}`, 'ride-marker-pickup');
        putMarker('destinationMarker', ride.destinationLatitude, ride.destinationLongitude, `Trip destination · ${ride.destinationAddress}`, 'ride-marker-destination');
        $('#passenger-location-status').textContent = 'RIDE OFFER';
        $('#driver-map-message').textContent = 'Review this pickup on the map. Accept the offer to reserve the trip and start live driver tracking.';
        const bounds = L.latLngBounds([[Number(ride.pickupLatitude), Number(ride.pickupLongitude)], [Number(ride.destinationLatitude), Number(ride.destinationLongitude)]]);
        if (state.driverMarker) bounds.extend(state.driverMarker.getLatLng());
        state.map.fitBounds(bounds.pad(.2), {maxZoom: 14});
        setTimeout(() => state.map.invalidateSize(), 50);
        refreshDriverMapPosition();
    }

    async function refreshDriverMapPosition() {
        if (!state.map) return;
        try {
            const point = await R.api('/drivers/location');
            putMarker('driverMarker', point.latitude, point.longitude, 'Your current location', 'ride-marker-driver');
            if (!state.activeRide && !state.previewRide) state.map.setView([Number(point.latitude), Number(point.longitude)], Math.max(14, state.map.getZoom()));
        } catch { /* Driver may not have shared a fresh position yet. */
        }
    }

    function setAvailabilityView(status) {
        state.availability = status;
        const online = status !== 'OFFLINE';
        const toggle = $('#availability-toggle');
        const offerWaiting = status === 'RESERVED' && state.activeRide?.status === 'DRIVER_ASSIGNED';
        const onTrip = status === 'RESERVED' || status === 'ON_TRIP';
        toggle.setAttribute('aria-pressed', String(online));
        toggle.setAttribute('aria-label', offerWaiting ? 'A ride offer is waiting for your response' : onTrip ? 'Availability is managed by your active trip' : online ? 'Go offline' : 'Go online');
        toggle.classList.toggle('on', online);
        toggle.disabled = onTrip || !state.approved;
        $('#availability-title').textContent = offerWaiting ? 'Ride offer received' : R.pretty(status);
        $('#availability-copy').textContent = offerWaiting ? 'A passenger requested a ride. Review the pickup, then accept or decline the offer below.' : status === 'AVAILABLE' ? 'You are online and available for nearby passenger requests.' : onTrip ? 'You have an accepted or active trip. Availability will update when the trip ends.' : 'Go online when you are ready to receive requests. Your location is shared only while you are online.';
        $('#location-state').textContent = online ? 'SHARING LOCATION' : 'OFFLINE';
    }

    function currentPosition() {
        return R.getCurrentPosition();
    }

    async function sendLocation(position, quiet = false) {
        const now = Date.now();
        if (quiet && now - state.lastLocationSent < 7000) return;
        const latitude = position.coords.latitude;
        const longitude = position.coords.longitude;
        const data = await R.api('/drivers/location', {method: 'PUT', body: JSON.stringify({latitude, longitude})});
        state.lastLocationSent = now;
        putMarker('driverMarker', data.latitude, data.longitude, 'Your current location', 'ride-marker-driver');
        if (!state.activeRide && !state.previewRide && state.map) {
            state.map.setView([Number(data.latitude), Number(data.longitude)], Math.max(14, state.map.getZoom()));
        }
        $('#location-readout').textContent = `Shared ${Number(data.latitude).toFixed(5)}, ${Number(data.longitude).toFixed(5)} · ${R.formatDate(data.updatedAt)}`;
    }

    async function startOnline() {
        const toggle = $('#availability-toggle');
        toggle.disabled = true;
        let availabilityUpdated = false;
        try {
            const position = await currentPosition();
            const result = await R.api('/drivers/availability', {
                method: 'PATCH',
                body: JSON.stringify({status: 'AVAILABLE'})
            });
            availabilityUpdated = true;
            state.approved = true;
            $('#verification-title').textContent = 'Your account is approved';
            $('#verification-copy').textContent = 'You are ready to receive requests while your account is available.';
            await sendLocation(position);
            setAvailabilityView(result.availabilityStatus || 'AVAILABLE');
            startLocationWatch();
            await refreshDriverMapPosition();
            await refreshOffers();
            R.toast('You are online.');
        } catch (error) {
            if (availabilityUpdated) await R.api('/drivers/availability', {
                method: 'PATCH',
                body: JSON.stringify({status: 'OFFLINE'})
            }).catch(() => {
            });
            setAvailabilityView('OFFLINE');
            if (locationHelp && !availabilityUpdated) locationHelp.textContent = error.message;
            if (error.status === 403 || /approved|verification/i.test(error.message)) {
                $('#verification-title').textContent = 'Approval needed before going online';
                $('#verification-copy').textContent = 'RideNow operations must approve your driver application first. Ask an administrator to review it, then use Refresh status.';
                R.toast('Your driver account is not approved yet. Ask an administrator to review your application.', true);
            } else R.toast(error.message, true);
        } finally {
            toggle.disabled = false;
        }
    }

    async function goOffline() {
        const toggle = $('#availability-toggle');
        toggle.disabled = true;
        try {
            const result = await R.api('/drivers/availability', {
                method: 'PATCH',
                body: JSON.stringify({status: 'OFFLINE'})
            });
            stopLocationWatch();
            setAvailabilityView(result.availabilityStatus || 'OFFLINE');
            if (state.driverMarker) {
                state.map?.removeLayer(state.driverMarker);
                state.driverMarker = null;
            }
            R.toast('You are offline.');
        } catch (error) {
            R.toast(error.message, true);
        } finally {
            toggle.disabled = false;
        }
    }

    function startLocationWatch() {
        if (!navigator.geolocation) return;
        currentPosition()
            .then(position => sendLocation(position, true))
            .catch(error => {
                if (!state.locationWarningShown) {
                    const message = R.locationErrorMessage(error);
                    if (locationHelp) locationHelp.textContent = message;
                    R.toast(message, true);
                    state.locationWarningShown = true;
                }
            });
        if (state.watchId == null) {
            state.watchId = navigator.geolocation.watchPosition(position => sendLocation(position, true).catch(() => {
            }), error => {
                const message = R.locationErrorMessage(error);
                if (locationHelp) locationHelp.textContent = message;
                R.toast(message, true);
            }, {
                enableHighAccuracy: true,
                maximumAge: 5000,
                timeout: 15000
            });
        }
        if (state.locationHeartbeat == null) {
            state.locationHeartbeat = setInterval(async () => {
                try {
                    await sendLocation(await currentPosition(), true);
                } catch (error) {
                    if (!state.locationWarningShown) {
                        const message = error.message || R.locationErrorMessage(error);
                        if (locationHelp) locationHelp.textContent = message;
                        R.toast(message, true);
                        state.locationWarningShown = true;
                    }
                }
            }, 30000);
        }
    }

    function stopLocationWatch() {
        if (state.watchId != null && navigator.geolocation) navigator.geolocation.clearWatch(state.watchId);
        state.watchId = null;
        if (state.locationHeartbeat != null) clearInterval(state.locationHeartbeat);
        state.locationHeartbeat = null;
    }

    async function shareLocation() {
        try {
            const position = await currentPosition();
            await sendLocation(position);
            if (locationHelp) locationHelp.textContent = 'Location permission is working. RideNow will update your location while you are online.';
            R.toast('Your current location was shared.');
        } catch (error) {
            if (locationHelp) locationHelp.textContent = error.message;
            R.toast(error.message, true);
        }
    }

    async function refreshStatus() {
        const refreshButton = $('#refresh-driver');
        refreshButton.disabled = true;
        try {
            const profile = await R.api('/drivers/me');
            state.approved = profile.verificationStatus === 'APPROVED';
            $('#share-location').disabled = !state.approved;
            $('#driver-id').textContent = profile.driverId || 'Not available';
            $('#driver-verification').textContent = R.pretty(profile.verificationStatus);
            $('#verification-title').textContent = profile.verificationStatus === 'APPROVED' ? 'Your account is approved' : profile.verificationStatus === 'REJECTED' ? 'Your application was not approved' : 'Your application is waiting for review';
            $('#verification-copy').textContent = profile.verificationStatus === 'APPROVED' ? 'You can go online when you are ready. RideNow will ask for location permission.' : profile.verificationStatus === 'REJECTED' ? 'RideNow operations did not approve this application. Contact support if you think this is a mistake.' : 'An administrator must approve your driver and vehicle application before you can go online.';
            if (!state.approved) setAvailabilityView('OFFLINE');
            else setAvailabilityView(profile.availabilityStatus || 'OFFLINE');
            const vehicle = profile.vehicle;
            if (vehicle) {
                const fields = document.querySelectorAll('#vehicle .vehicle-detail-grid b');
                fields[2].textContent = R.pretty(vehicle.vehicleCategory);
                fields[3].textContent = `${vehicle.color} ${vehicle.make} ${vehicle.model} · ${vehicle.licensePlate}`;
            }
            if (state.approved) {
                try {
                    const location = await R.api('/drivers/location');
                    $('#location-readout').textContent = `Last shared ${Number(location.latitude).toFixed(5)}, ${Number(location.longitude).toFixed(5)} · ${R.formatDate(location.updatedAt)}`;
                } catch {
                    $('#location-readout').textContent = 'No recent location is available.';
                }
                if (profile.availabilityStatus && profile.availabilityStatus !== 'OFFLINE') {
                    await refreshDriverMapPosition();
                    startLocationWatch();
                }
                await refreshActiveRide();
                await refreshOffers();
            } else {
                $('#location-readout').textContent = 'Location sharing becomes available after approval.';
                $('#offers-list').innerHTML = '<p class="empty-copy">Your application must be approved before ride offers are available.</p>';
                $('#driver-active-ride').classList.add('hidden');
            }
        } catch (error) {
            $('#verification-title').textContent = error.status === 403 ? 'Sign in with a driver account' : 'Could not load your driver profile';
            $('#verification-copy').textContent = error.status === 403 ? 'This page requires a driver account. Sign out, then sign in with the driver account you registered.' : error.message;
            R.toast(error.message, true);
        } finally {
            refreshButton.disabled = false;
        }
    }

    async function refreshOffers() {
        const list = $('#offers-list');
        try {
            const offers = await R.api('/matching/offers/pending');
            state.pendingOffers = offers || [];
            if (!state.pendingOffers.length) {
                list.innerHTML = '<p class="empty-copy">No ride requests right now. Keep this page open while online.</p>';
                if (!state.activeRide) {
                    state.previewRide = null;
                    renderTripMap(null);
                }
                return;
            }
            const rides = await Promise.all(state.pendingOffers.map(offer => R.api(`/matching/offers/${offer.offerId}/ride`).then(ride => ({
                offer,
                ride
            })).catch(() => null)));
            const valid = rides.filter(Boolean);
            list.innerHTML = valid.length ? valid.map(({
                                                           offer,
                                                           ride
                                                       }) => `<article class="offer-card"><div class="offer-top"><span class="status-chip">NEW REQUEST</span><small>Expires ${R.formatDate(offer.expiresAt)}</small></div><div class="trip-route-summary"><span><i class="pin-dot pickup-dot"></i>${R.escapeHtml(ride.pickupAddress)}</span><span><i class="pin-dot destination-dot"></i>${R.escapeHtml(ride.destinationAddress)}</span></div><div class="trip-stats"><span><b>${Number(ride.estimatedDistanceKm).toFixed(1)} km</b><small>Distance</small></span><span><b>${ride.estimatedDurationMinutes} min</b><small>Estimated time</small></span><span><b>${R.escapeHtml(ride.vehicleCategory)}</b><small>Category</small></span></div><div class="inline-actions"><button class="button button-outline" data-view-offer="${R.escapeHtml(offer.offerId)}">View pickup on map</button><a class="button button-outline" target="_blank" rel="noopener" href="https://www.google.com/maps/dir/?api=1&origin=My+Location&destination=${ride.pickupLatitude},${ride.pickupLongitude}&travelmode=driving">Navigate to pickup</a><button class="button button-lime" data-offer-action="accept" data-offer-id="${R.escapeHtml(offer.offerId)}">Accept ride</button><button class="button button-outline" data-offer-action="reject" data-offer-id="${R.escapeHtml(offer.offerId)}">Decline</button></div></article>`).join('') : '<p class="empty-copy">No active offers. Refresh to check again.</p>';
            if (valid.length && !state.activeRide) renderOfferMap(valid[0].ride);
            list.querySelectorAll('[data-view-offer]').forEach(button => button.addEventListener('click', () => {
                const selected = valid.find(({offer}) => offer.offerId === button.dataset.viewOffer);
                if (selected) renderOfferMap(selected.ride);
            }));
            list.querySelectorAll('[data-offer-action]').forEach(button => button.addEventListener('click', () => handleOffer(button)));
        } catch (error) {
            list.innerHTML = `<p class="empty-copy">${R.escapeHtml(error.message)}. Make sure your account is approved.</p>`;
        }
    }

    async function handleOffer(button) {
        button.disabled = true;
        const action = button.dataset.offerAction;
        try {
            await R.api(`/matching/offers/${button.dataset.offerId}/${action}`, {method: 'POST'});
            R.toast(action === 'accept' ? 'Ride accepted.' : 'Ride declined.');
            await refreshOffers();
            await refreshActiveRide();
        } catch (error) {
            R.toast(error.message, true);
            await refreshOffers();
        }
    }

    async function refreshActiveRide() {
        const card = $('#driver-active-ride');
        try {
            const ride = await R.api('/drivers/rides/active');
            state.activeRide = ride;
            if (!ride) {
                card.classList.add('hidden');
                card.innerHTML = '';
                renderTripMap(null);
                if (state.availability === 'ON_TRIP' || state.availability === 'RESERVED') setAvailabilityView('AVAILABLE');
                return;
            }
            state.approved = true;
            setAvailabilityView(ride.status === 'IN_PROGRESS' ? 'ON_TRIP' : 'RESERVED');
            card.classList.remove('hidden');
            const actions = {
                ACCEPTED: ['arriving', 'Mark as arriving'],
                DRIVER_ARRIVING: ['start', 'Start trip'],
                IN_PROGRESS: ['complete', 'Complete trip']
            };
            const action = actions[ride.status];
            const approaching = ['DRIVER_ASSIGNED', 'ACCEPTED', 'DRIVER_ARRIVING'].includes(ride.status);
            const directions = approaching
                ? `https://www.google.com/maps/dir/?api=1&origin=My+Location&destination=${ride.pickupLatitude},${ride.pickupLongitude}&travelmode=driving`
                : `https://www.google.com/maps/dir/?api=1&origin=My+Location&destination=${ride.destinationLatitude},${ride.destinationLongitude}&travelmode=driving`;
            const directionsLabel = approaching ? 'Navigate to pickup' : 'Navigate to destination';
            const canCancel = ['DRIVER_ASSIGNED', 'ACCEPTED', 'DRIVER_ARRIVING'].includes(ride.status);
            const rideTitle = ride.status === 'DRIVER_ASSIGNED' ? 'Passenger request — accept or decline below' : R.pretty(ride.status);
            card.innerHTML = `<div class="card-heading"><div><p class="eyebrow">${ride.status === 'DRIVER_ASSIGNED' ? 'NEW RIDE OFFER' : 'CURRENT TRIP'}</p><h2>${R.escapeHtml(rideTitle)}</h2></div><span class="status-chip">${R.escapeHtml(R.pretty(ride.status))}</span></div><div class="trip-route-summary"><span><i class="pin-dot pickup-dot"></i>${R.escapeHtml(ride.pickupAddress)}</span><span><i class="pin-dot destination-dot"></i>${R.escapeHtml(ride.destinationAddress)}</span></div><div class="trip-stats"><span><b>${Number(ride.estimatedDistanceKm).toFixed(1)} km</b><small>Distance</small></span><span><b>${ride.estimatedDurationMinutes} min</b><small>Estimated time</small></span><span><b>${R.escapeHtml(ride.vehicleCategory)}</b><small>Category</small></span></div><div class="inline-actions">${action ? `<button class="button button-lime" id="advance-trip" data-action="${action[0]}">${action[1]}</button>` : ''}${canCancel ? '<button class="button button-danger" id="driver-cancel-trip">Cancel trip</button>' : ''}<a class="button button-outline" target="_blank" rel="noopener" href="${directions}">${directionsLabel}</a></div>`;
            $('#advance-trip', card)?.addEventListener('click', () => advanceTrip(ride.rideId, action[0]));
            $('#driver-cancel-trip', card)?.addEventListener('click', () => advanceTrip(ride.rideId, 'cancel'));
            renderTripMap(ride);
            await refreshDriverMapPosition();
        } catch (error) {
            if (!String(error.message).includes('404')) R.toast(error.message, true);
        }
    }

    async function advanceTrip(rideId, action) {
        try {
            await R.api(`/drivers/rides/${rideId}/${action}`, {method: 'PATCH'});
            R.toast(action === 'complete' ? 'Trip completed.' : action === 'cancel' ? 'Trip cancelled.' : 'Trip status updated.');
            await refreshActiveRide();
            await refreshOffers();
        } catch (error) {
            R.toast(error.message, true);
        }
    }

    $('#availability-toggle').addEventListener('click', () => state.availability === 'AVAILABLE' ? goOffline() : state.availability === 'OFFLINE' ? startOnline() : null);
    $('#share-location').addEventListener('click', shareLocation);
    $('#refresh-offers').addEventListener('click', refreshOffers);
    $('#refresh-driver').addEventListener('click', refreshStatus);
    $('#driver-id').textContent = R.session().user?.sub || 'Not available';
    initTripMap();
    if (!state.map) $('#driver-map-message').textContent = 'The map could not load. Check your internet connection, then refresh this page.';
    refreshStatus();
    state.poll = setInterval(() => {
        if (state.approved && state.availability !== 'OFFLINE') {
            if (state.availability === 'AVAILABLE' || state.activeRide?.status === 'DRIVER_ASSIGNED') refreshOffers();
            refreshActiveRide();
        }
    }, 7000);
    window.addEventListener('beforeunload', stopLocationWatch);
});
