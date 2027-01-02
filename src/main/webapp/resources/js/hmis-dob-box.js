/*
 * Typed date of birth boxes (input class "hmis-dob-input"), issue #27453.
 * Enter must not submit the form or run the default button (phone search).
 * The user goes on with Tab or with a button.
 *
 * The listener works in the capture phase, so it also stops the Enter handlers
 * of the date box and of p:defaultCommand. It covers boxes that AJAX renders
 * later. The calendar panel is a different element, so Enter still selects a
 * day there.
 */
(function () {
    'use strict';
    if (window.hmisDobBoxLoaded) {
        return;
    }
    window.hmisDobBoxLoaded = true;

    document.addEventListener('keydown', function (event) {
        var target = event.target;
        if (event.key === 'Enter' && target && target.classList && target.classList.contains('hmis-dob-input')) {
            event.preventDefault();
            event.stopPropagation();
        }
    }, true);
}());
