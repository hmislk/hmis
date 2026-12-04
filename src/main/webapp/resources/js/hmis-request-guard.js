/*
 * Browser guard against repeated form submits.
 * - A second full (non-AJAX) submit of the same form by the same control
 *   (button) within 2 seconds is ignored; a different button is not. Buttons are not disabled.
 * - When the server answers an AJAX request with status 429 or 503, a short notice
 *   is shown.
 */
(function () {
    'use strict';
    if (window.hmisRequestGuardLoaded) {
        return;
    }
    window.hmisRequestGuardLoaded = true;

    var WINDOW_MS = 2000;
    var NOTICE_MS = 5000;

    function isGuarded(form) {
        return form && form.nodeType === 1 && form.target !== '_blank';
    }

    function controlKey(submitter) {
        if (!submitter || submitter.nodeType !== 1) {
            return '';
        }
        return (submitter.id || submitter.name || '') + '|' + (submitter.value || '');
    }

    function tooSoon(form, key) {
        var last = form.__hmisLastSubmit;
        return last && form.__hmisLastKey === key && (Date.now() - last) < WINDOW_MS;
    }

    // Normal submit (button click, Enter key)
    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (!isGuarded(form)) {
            return;
        }
        var key = controlKey(event.submitter);
        if (tooSoon(form, key)) {
            event.preventDefault();
            event.stopImmediatePropagation();
            return;
        }
        form.__hmisLastSubmit = Date.now();
        form.__hmisLastKey = key;
        // If another handler cancels this submit, it must not count
        setTimeout(function () {
            if (event.defaultPrevented) {
                form.__hmisLastSubmit = 0;
            }
        }, 0);
    }, true);

    // Script submit (form.submit() does not raise a submit event)
    var nativeSubmit = HTMLFormElement.prototype.submit;
    HTMLFormElement.prototype.submit = function () {
        if (isGuarded(this)) {
            if (tooSoon(this, '')) {
                return;
            }
            this.__hmisLastSubmit = Date.now();
            this.__hmisLastKey = '';
        }
        return nativeSubmit.apply(this, arguments);
    };

    function showNotice(seconds) {
        var id = 'hmisRequestGuardNotice';
        var box = document.getElementById(id);
        if (!box) {
            box = document.createElement('div');
            box.id = id;
            box.setAttribute('role', 'alert');
            box.style.cssText = 'position:fixed;top:10px;left:50%;transform:translateX(-50%);z-index:100000;'
                    + 'background:#fff3cd;color:#664d03;border:1px solid #ffecb5;border-radius:4px;'
                    + 'padding:8px 16px;font-size:14px;box-shadow:0 2px 6px rgba(0,0,0,.2);';
            document.body.appendChild(box);
        }
        box.textContent = 'The system is busy with your earlier requests. Please wait '
                + (seconds || 5) + ' seconds and try again.';
        box.style.display = 'block';
        clearTimeout(box.__hideTimer);
        box.__hideTimer = setTimeout(function () {
            box.style.display = 'none';
        }, NOTICE_MS);
    }

    if (window.jQuery) {
        window.jQuery(document).on('pfAjaxError', function (event, xhr) {
            if (xhr && (xhr.status === 429 || xhr.status === 503)) {
                var retry = parseInt(xhr.getResponseHeader && xhr.getResponseHeader('Retry-After'), 10);
                showNotice(isNaN(retry) ? 5 : retry);
            }
        });
    }
})();
