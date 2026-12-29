/*
 * Age boxes next to a date of birth box with the id calNewPtDob.
 * A typed age is sent to the server, and the answer draws the date box again.
 * Until then the date box is off, so that Save cannot send the old date.
 */
function ageBoxSends(cfg) {
    var dateBox = $(PrimeFaces.escapeClientId(cfg.source.replace(/[^:]+$/, 'calNewPtDob_input')));
    dateBox.prop('disabled', true);
    // No answer: the date box is not drawn again
    $(document).one('pfAjaxError', function () {
        dateBox.prop('disabled', false);
    });
}
