/*
 * One active tab lock.
 *
 * Most controllers are session scoped, and all tabs of one browser profile
 * share one session. Work in two tabs at the same time can save the data of
 * one tab into the record that the other tab opened.
 *
 * Each page load claims "active" in localStorage. All other tabs of the same
 * application get a storage event and lock: a cover with a "Use here" button
 * hides the page, and the tab sends no clicks, keys, form submits or
 * PrimeFaces AJAX requests (p:poll included). "Use here" claims active again,
 * so the other tabs lock.
 *
 * Each tab that a claim locks writes a reply. The active tab counts the
 * replies and shows a large red warning bar at the top of the page. The user
 * cannot close the bar. When a locked tab closes or leaves the page, it writes
 * a "gone" message; when no other tab is open, the bar goes away. A closed tab
 * or a reloaded page sends no reply, so it causes no warning.
 *
 * The id is per page load, not per tab, so a reload or the browser's
 * "Duplicate tab" gives a new id. A page restored from the back-forward cache
 * claims again.
 *
 * This is a guard against mistakes, not a security control.
 */
(function () {
    'use strict';
    if (window.hmisTabLockLoaded) {
        return;
    }
    window.hmisTabLockLoaded = true;

    var storage;
    try {
        storage = window.localStorage;
        storage.setItem('hmisTabLockTest', '1');
        storage.removeItem('hmisTabLockTest');
    } catch (e) {
        return; // No localStorage (for example a blocked storage): no lock.
    }

    // One set of keys for each application (context path) on this host.
    var appPath = window.location.pathname.split('/')[1] || 'root';
    // The page load that is active now.
    var KEY = 'hmisActiveTab:' + appPath;
    // A locked tab tells the active tab that it is open.
    var REPLY_KEY = 'hmisTabLockReply:' + appPath;
    // A tab tells the others that it closed or left the page.
    var GONE_KEY = 'hmisTabLockGone:' + appPath;
    var instanceId = Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10);

    var locked = false;
    var cover = null;
    var warning = null;
    // Ids of the other open tabs that replied to this tab's claim.
    var otherTabs = {};

    function firstPart(value) {
        return value ? String(value).split('|')[0] : null;
    }

    function secondPart(value) {
        return value ? String(value).split('|')[1] : null;
    }

    function write(key, value) {
        try {
            // The time makes the value new each time, so other tabs always get
            // a storage event.
            storage.setItem(key, value + '|' + Date.now());
        } catch (e) {
            // Ignore: without storage there is no lock.
        }
    }

    function claim() {
        otherTabs = {};
        updateWarning();
        write(KEY, instanceId);
    }

    function addStyles() {
        if (document.getElementById('hmisTabLockStyles') || !document.head) {
            return;
        }
        var style = document.createElement('style');
        style.id = 'hmisTabLockStyles';
        style.textContent =
                '#hmisTabLockWarning{position:sticky;top:0;z-index:2147482000;display:flex;align-items:center;'
                + 'gap:18px;padding:16px 24px;color:#fff;font-family:inherit;'
                + 'background:linear-gradient(135deg,#991b1b 0%,#dc2626 55%,#ef4444 100%);'
                + 'box-shadow:0 6px 20px rgba(153,27,27,0.45);border-bottom:3px solid #7f1d1d;}'
                + '#hmisTabLockWarning .hmis-tl-icon{flex:0 0 auto;width:56px;height:56px;border-radius:50%;'
                + 'display:flex;align-items:center;justify-content:center;font-size:28px;'
                + 'background:rgba(255,255,255,0.18);box-shadow:0 0 0 0 rgba(255,255,255,0.6);'
                + 'animation:hmisTlPulse 1.8s ease-out infinite;}'
                + '#hmisTabLockWarning .hmis-tl-text{flex:1 1 auto;min-width:0;}'
                + '#hmisTabLockWarning .hmis-tl-title{margin:0 0 4px 0;font-size:1.3rem;font-weight:700;'
                + 'letter-spacing:0.2px;line-height:1.3;}'
                + '#hmisTabLockWarning .hmis-tl-body{margin:0;font-size:1rem;line-height:1.45;opacity:0.95;}'
                + '#hmisTabLockWarning .hmis-tl-badge{flex:0 0 auto;padding:6px 14px;border-radius:999px;'
                + 'background:#fff;color:#991b1b;font-weight:700;font-size:0.9rem;white-space:nowrap;'
                + 'box-shadow:0 2px 6px rgba(0,0,0,0.2);}'
                + '@keyframes hmisTlPulse{0%{box-shadow:0 0 0 0 rgba(255,255,255,0.6);}'
                + '70%{box-shadow:0 0 0 14px rgba(255,255,255,0);}100%{box-shadow:0 0 0 0 rgba(255,255,255,0);}}'
                + '@media (max-width:640px){#hmisTabLockWarning{flex-wrap:wrap;padding:12px 16px;}'
                + '#hmisTabLockWarning .hmis-tl-badge{display:none;}}'
                + '@media (prefers-reduced-motion:reduce){#hmisTabLockWarning .hmis-tl-icon{animation:none;}}';
        document.head.appendChild(style);
    }

    function buildCover() {
        var el = document.createElement('div');
        el.id = 'hmisTabLockCover';
        el.setAttribute('role', 'alertdialog');
        el.setAttribute('aria-modal', 'true');
        el.setAttribute('aria-labelledby', 'hmisTabLockTitle');
        el.style.cssText = 'position:fixed;inset:0;z-index:2147483000;display:flex;'
                + 'align-items:center;justify-content:center;background:rgba(33,37,41,0.75);';
        el.innerHTML =
                '<div style="background:#fff;max-width:460px;margin:16px;padding:24px;border-radius:8px;'
                + 'box-shadow:0 8px 24px rgba(0,0,0,0.3);font-family:inherit;color:#212529;">'
                + '<h5 id="hmisTabLockTitle" style="margin:0 0 12px 0;">'
                + '<i class="fa fa-clone" style="margin-right:8px;"></i>HMIS is open in another tab</h5>'
                + '<p style="margin:0 0 8px 0;">You opened HMIS in a different tab or window of this browser. '
                + 'All tabs use the same login, so work in one tab only.</p>'
                + '<p style="margin:0 0 16px 0;">To work in this tab, click <b>Use here</b>. The other tab then stops. '
                + 'The data on this page can be old. Check the patient and the bill before you save.</p>'
                + '<div style="text-align:right;">'
                + '<button type="button" id="hmisTabLockUseHere" class="btn btn-primary">'
                + '<i class="fa fa-check" style="margin-right:6px;"></i>Use here</button>'
                + '</div></div>';
        el.querySelector('#hmisTabLockUseHere').addEventListener('click', function () {
            unlock();
            claim();
        });
        return el;
    }

    // The warning bar has no close button: it goes away only when no other
    // tab is open.
    function buildWarning() {
        var el = document.createElement('div');
        el.id = 'hmisTabLockWarning';
        el.setAttribute('role', 'alert');
        el.setAttribute('aria-live', 'assertive');
        el.innerHTML =
                '<div class="hmis-tl-icon"><i class="fa fa-triangle-exclamation"></i></div>'
                + '<div class="hmis-tl-text">'
                + '<p class="hmis-tl-title">Warning: HMIS is open in another tab</p>'
                + '<p class="hmis-tl-body"></p>'
                + '</div>'
                + '<div class="hmis-tl-badge"><i class="fa fa-circle-check" style="margin-right:6px;"></i>'
                + 'This tab is active</div>';
        return el;
    }

    function countOtherTabs() {
        return Object.keys(otherTabs).length;
    }

    function updateWarning() {
        var count = countOtherTabs();
        if (locked || count === 0 || !document.body) {
            if (warning && warning.parentNode) {
                warning.parentNode.removeChild(warning);
            }
            return;
        }
        addStyles();
        if (!warning) {
            warning = buildWarning();
        }
        warning.querySelector('.hmis-tl-body').textContent = (count === 1
                ? 'HMIS is also open in 1 other tab of this browser. That tab is stopped. '
                : 'HMIS is also open in ' + count + ' other tabs of this browser. Those tabs are stopped. ')
                + 'Work in this tab only. Close the other '
                + (count === 1 ? 'tab' : 'tabs') + ', and this warning goes away.';
        if (!warning.parentNode) {
            document.body.insertBefore(warning, document.body.firstChild);
        }
    }

    function lock() {
        if (locked) {
            return;
        }
        locked = true;
        otherTabs = {};
        updateWarning();
        if (!cover) {
            cover = buildCover();
        }
        if (document.body && !cover.parentNode) {
            document.body.appendChild(cover);
        }
        if (document.activeElement && document.activeElement.blur) {
            document.activeElement.blur();
        }
        var button = cover.querySelector('#hmisTabLockUseHere');
        if (button) {
            button.focus();
        }
    }

    function unlock() {
        locked = false;
        if (cover && cover.parentNode) {
            cover.parentNode.removeChild(cover);
        }
    }

    function isCoverEvent(event) {
        return cover && event.target && cover.contains(event.target);
    }

    function blockWhenLocked(event) {
        if (locked && !isCoverEvent(event)) {
            event.preventDefault();
            event.stopImmediatePropagation();
        }
    }

    // Stop input in a locked tab before page handlers see it.
    ['keydown', 'keypress', 'click', 'mousedown', 'submit'].forEach(function (type) {
        window.addEventListener(type, blockWhenLocked, true);
    });

    // Stop PrimeFaces AJAX requests (buttons, p:poll, remote commands) in a
    // locked tab.
    function wrapPrimeFacesAjax() {
        var request = window.PrimeFaces && PrimeFaces.ajax && PrimeFaces.ajax.Request;
        if (!request || typeof request.handle !== 'function' || request.handle.hmisTabLock) {
            return;
        }
        var original = request.handle;
        var wrapped = function () {
            if (locked) {
                return Promise.resolve();
            }
            return original.apply(this, arguments);
        };
        wrapped.hmisTabLock = true;
        request.handle = wrapped;
    }
    wrapPrimeFacesAjax();

    // Read the stored value, not the event value: when two tabs load at the
    // same time, the later claim wins and only the other tab locks. Also
    // catches a claim this tab did not get as an event (for example while the
    // page was frozen in the background).
    function checkOwner() {
        var owner = firstPart(storage.getItem(KEY));
        if (owner && owner !== instanceId) {
            lock();
        }
        return owner;
    }

    window.addEventListener('storage', function (event) {
        if (event.storageArea !== storage) {
            return;
        }
        if (event.key === KEY) {
            var owner = checkOwner();
            if (owner && owner !== instanceId) {
                write(REPLY_KEY, owner + '|' + instanceId);
            }
        } else if (event.key === REPLY_KEY) {
            if (!locked && firstPart(event.newValue) === instanceId) {
                otherTabs[secondPart(event.newValue)] = true;
                updateWarning();
            }
        } else if (event.key === GONE_KEY) {
            var gone = firstPart(event.newValue);
            if (gone && otherTabs[gone]) {
                delete otherTabs[gone];
                updateWarning();
            }
        }
    });

    document.addEventListener('visibilitychange', function () {
        if (document.visibilityState === 'visible') {
            checkOwner();
        }
    });
    window.addEventListener('focus', checkOwner);

    // Tell the active tab that this page is closing or leaving.
    window.addEventListener('pagehide', function () {
        write(GONE_KEY, instanceId);
    });

    // A page restored from the back-forward cache is the page the user now
    // works on.
    window.addEventListener('pageshow', function (event) {
        if (event.persisted) {
            unlock();
            claim();
        }
    });

    document.addEventListener('DOMContentLoaded', function () {
        wrapPrimeFacesAjax();
        if (locked && cover && !cover.parentNode) {
            document.body.appendChild(cover);
        }
        updateWarning();
    });

    claim();
})();
