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

    // When another handler cancels the submit of an "open bill" button, no bill opens:
    // release the buttons. A cancelled submit of another button, or of an unknown one,
    // does not release them; the timer and browser Back still do.
    // On window with capture, because hmis-request-guard.js ends the event at document.
    window.addEventListener('submit', function (event) {
        var submitter = event.submitter;
        if (!submitter || !submitter.classList.contains('js-open-bill')) {
            return;
        }
        setTimeout(function () {
            if (event.defaultPrevented) {
                release();
            }
        }, 0);
    }, true);

    window.addEventListener('pageshow', function (event) {
        if (event.persisted) {
            release();
        }
    });
})();
