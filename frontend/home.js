document.addEventListener('DOMContentLoaded', () => {
    const {session, pageForRole} = window.RideNow;
    const current = session();
    if (current.token && current.user?.role) {
        const target = pageForRole(current.user.role);
        const action = document.querySelector('.header-actions');
        action.innerHTML = `<span class="signed-in-label">Signed in as ${window.RideNow.escapeHtml(current.user.email)}</span><a class="button button-lime" href="${target}">Open your dashboard ↗</a><button class="button button-quiet" data-action="signout">Sign out</button>`;
    }
});
