/*
 * One bill opens at a time.
 * - After a click on an "open bill" button, more clicks on these buttons of the
 *   page are ignored. The buttons need the style class "js-open-bill" and call
 *   hmisOpenBill(this) from onclick.
 * - The buttons are released after 60 seconds (the request did not finish, or
 *   the bill opened in another tab) and at once when browser
 *   Back restores the page.
 * The buttons are not set to disabled, so the clicked button is still submitted.
 */
(function () {
    'use strict';
    if (window.hmisOpenBill) {
        return;
    }

    var RELEASE_MS = 60000;
    var timer = null;

    function release() {
        clearTimeout(timer);
        timer = null;
        document.querySelectorAll('.js-open-bill').forEach(function (button) {
            button.classList.remove('ui-state-disabled');
        });
    }

    window.hmisOpenBill = function (button) {
        if (timer !== null) {
            return false;
        }
        timer = setTimeout(release, RELEASE_MS);
        button.classList.add('ui-state-disabled');
        return true;
    };

    window.addEventListener('pageshow', function (event) {
        if (event.persisted) {
            release();
        }
    });
})();
