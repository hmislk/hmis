/*
 * One active tab lock.
 *
 * Most controllers are session scoped, and all tabs of one browser profile
 * share one session. Work in two tabs at the same time can save the data of
 * one tab into the record that the other tab opened.
 *
 * Each page load claims "active" in localStorage. All other tabs of the same
 * application get a storage event and lock: a cover with a "Use here" button
 * hides the page. "Use here" claims active again, so the other tabs lock.
 *
 * Each tab that a claim locks writes a reply. The active tab counts the
 * replies. While one or more other tabs are open, the active tab is blocked
 * too, like the monthly password change page: a cover hides the page and
 * tells the user to close the other tabs. When a locked tab closes or leaves
 * the page, it writes a "gone" message; when no other tab is open, the cover
 * goes away and the user can work again. "Check again" claims again, so a tab
 * that closed without a "gone" message (for example a crash) stops blocking.
 *
 * A blocked tab (locked, or active with other tabs open) sends no clicks,
 * keys, form submits or PrimeFaces AJAX requests (p:poll included).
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

    // One set of keys for each application on this host. The template writes
    // the JSF context path into a meta tag, so all pages of one application
    // use the same keys, also when the application runs at the root ("").
    var appPath = (function () {
        var meta = document.querySelector('meta[name="hmis-tab-lock-context-path"]');
        var value = meta ? meta.getAttribute('content') : window.location.pathname.split('/')[1];
        value = value ? String(value).replace(/^\/+/, '') : '';
        return value || 'root';
    })();
    // The page load that is active now.
    var KEY = 'hmisActiveTab:' + appPath;
    // A locked tab tells the active tab that it is open.
    var REPLY_KEY = 'hmisTabLockReply:' + appPath;
    // A tab tells the others that it closed or left the page.
    var GONE_KEY = 'hmisTabLockGone:' + appPath;
    // The system name in the cover texts. The template writes the config
    // option "One Active Browser Tab Lock - System Name" (default HMIS) into
    // a meta tag.
    var systemName = (function () {
        var meta = document.querySelector('meta[name="hmis-tab-lock-system-name"]');
        var value = meta && meta.getAttribute('content');
        return value && value.trim() ? value.trim() : 'HMIS';
    })();
    var instanceId = Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10);

    var locked = false;
    // Cover of a locked tab.
    var cover = null;
    // Cover of the active tab while other tabs are open.
    var warning = null;
    // The page control that had focus before the warning opened.
    var focusBeforeWarning = null;
    // Ids of the other open tabs that replied to this tab's claim.
    var otherTabs = {};
    // While "Check again" collects replies: the ids that replied so far.
    // otherTabs keeps the old ids until the check ends, so the tab stays
    // blocked during the check.
    var recheckTabs = null;
    var recheckTimer = null;
    // Time for the other tabs to reply. Storage events come in a few ms.
    var RECHECK_MS = 700;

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

    function stopRecheck() {
        recheckTabs = null;
        if (recheckTimer) {
            clearTimeout(recheckTimer);
            recheckTimer = null;
        }
    }

    function claim() {
        stopRecheck();
        otherTabs = {};
        updateWarning();
        write(KEY, instanceId);
    }

    // Claim again, but stay blocked until the replies are in. Then only the
    // tabs that replied count as open.
    function recheck() {
        stopRecheck();
        recheckTabs = {};
        recheckTimer = setTimeout(function () {
            var replied = recheckTabs;
            stopRecheck();
            if (!locked) {
                otherTabs = replied;
                updateWarning();
            }
        }, RECHECK_MS);
        write(KEY, instanceId);
    }

    function countOtherTabs() {
        return Object.keys(otherTabs).length;
    }

    // True when the user must not work in this tab.
    function isBlocked() {
        return locked || countOtherTabs() > 0;
    }

    function addStyles() {
        if (document.getElementById('hmisTabLockStyles') || !document.head) {
            return;
        }
        // The covers use px sizes and reset common tags, so the page's root
        // font size and Bootstrap/PrimeFaces rules do not change them.
        var o = '.hmis-tl-overlay';
        var style = document.createElement('style');
        style.id = 'hmisTabLockStyles';
        style.textContent =
                o + '{position:fixed;inset:0;z-index:2147483000;display:flex;align-items:center;'
                + 'justify-content:center;padding:24px 16px;overflow-y:auto;background:rgba(15,23,42,0.65);'
                + '-webkit-backdrop-filter:blur(6px);backdrop-filter:blur(6px);animation:hmisTlFade .2s ease-out;'
                + 'font-family:"Segoe UI",system-ui,-apple-system,Roboto,Arial,sans-serif;font-size:16px;line-height:1.5;}'
                + o + ' *,' + o + ' *::before,' + o + ' *::after{box-sizing:border-box;}'
                + o + ' h2,' + o + ' p,' + o + ' ul,' + o + ' li{margin:0;padding:0;font-family:inherit;}'
                + o + ' .hmis-tl-card{width:100%;max-width:640px;margin:auto;background:#fff;border-radius:20px;'
                + 'overflow:hidden;color:#0f172a;text-align:center;'
                + 'box-shadow:0 24px 64px rgba(15,23,42,0.35),0 0 0 1px rgba(15,23,42,0.06);'
                + 'animation:hmisTlPop .25s cubic-bezier(.2,.9,.3,1.2);}'
                + o + ' .hmis-tl-accent{height:7px;background:linear-gradient(90deg,#2563eb,#7c3aed,#db2777);}'
                + o + ' .hmis-tl-content{padding:40px 48px 32px 48px;}'
                + o + ' .hmis-tl-badge-icon{width:96px;height:96px;margin:0 auto 22px auto;border-radius:50%;'
                + 'display:flex;align-items:center;justify-content:center;font-size:42px;color:#4f46e5;'
                + 'background:linear-gradient(135deg,#e0e7ff,#ede9fe);box-shadow:0 0 0 8px rgba(99,102,241,0.08);}'
                + o + ' .hmis-tl-heading{margin:0 0 12px 0;font-size:30px;font-weight:700;line-height:1.3;'
                + 'letter-spacing:-0.2px;color:#0f172a;}'
                + o + ' .hmis-tl-lead{margin:0 0 22px 0;font-size:18px;line-height:1.6;color:#475569;}'
                + o + ' .hmis-tl-note{display:flex;align-items:flex-start;gap:12px;margin:0 0 26px 0;'
                + 'padding:14px 18px;border-radius:12px;text-align:left;background:#fffbeb;border:1px solid #fde68a;'
                + 'color:#92400e;font-size:15px;line-height:1.5;}'
                + o + ' .hmis-tl-note i{flex:0 0 auto;margin-top:2px;font-size:18px;color:#d97706;}'
                // Risk list: what can go wrong with two tabs.
                + o + ' .hmis-tl-risks{margin:0 0 18px 0;padding:16px 20px;border-radius:12px;text-align:left;'
                + 'background:#fef2f2;border:1px solid #fecaca;}'
                + o + ' .hmis-tl-risks-title{display:flex;align-items:center;gap:10px;margin:0 0 10px 0;'
                + 'font-size:16px;font-weight:700;color:#991b1b;}'
                + o + ' .hmis-tl-risks ul{list-style:none;}'
                + o + ' .hmis-tl-risks li{display:flex;align-items:flex-start;gap:10px;margin:0 0 8px 0;'
                + 'font-size:15px;line-height:1.5;color:#7f1d1d;}'
                + o + ' .hmis-tl-risks li:last-child{margin-bottom:0;}'
                + o + ' .hmis-tl-risks li i{flex:0 0 auto;margin-top:4px;font-size:14px;color:#dc2626;}'
                + o + ' .hmis-tl-btn{display:flex;align-items:center;justify-content:center;gap:10px;width:100%;'
                + 'margin:0;padding:17px 24px;border:0;border-radius:12px;cursor:pointer;color:#fff;font-family:inherit;'
                + 'font-size:19px;font-weight:600;line-height:1.2;text-shadow:none;'
                + 'background:linear-gradient(135deg,#2563eb,#4f46e5);'
                + 'box-shadow:0 6px 16px rgba(79,70,229,0.32);transition:transform .15s,box-shadow .15s,filter .15s;}'
                + o + ' .hmis-tl-btn:hover{filter:brightness(1.08);transform:translateY(-1px);'
                + 'box-shadow:0 10px 22px rgba(79,70,229,0.42);}'
                + o + ' .hmis-tl-btn:active{transform:none;filter:brightness(0.97);}'
                + o + ' .hmis-tl-btn:focus-visible{outline:3px solid #a5b4fc;outline-offset:3px;}'
                + o + ' .hmis-tl-foot{display:block;margin:14px 0 0 0;font-size:14px;color:#64748b;}'
                // Active tab with other tabs open: red theme.
                + o + '.hmis-tl-danger .hmis-tl-accent{background:linear-gradient(90deg,#991b1b,#dc2626,#f97316);}'
                + o + '.hmis-tl-danger .hmis-tl-badge-icon{color:#dc2626;'
                + 'background:linear-gradient(135deg,#fee2e2,#ffedd5);box-shadow:0 0 0 0 rgba(220,38,38,0.35);'
                + 'animation:hmisTlPulse 1.8s ease-out infinite;}'
                + o + '.hmis-tl-danger .hmis-tl-count{display:inline-block;margin:0 0 14px 0;padding:4px 12px;'
                + 'border-radius:999px;background:#fee2e2;color:#991b1b;font-size:15px;font-weight:700;}'
                + o + '.hmis-tl-danger .hmis-tl-btn{color:#1e293b;background:#f1f5f9;border:1px solid #cbd5e1;'
                + 'box-shadow:none;font-size:18px;}'
                + o + '.hmis-tl-danger .hmis-tl-btn:hover{background:#e2e8f0;box-shadow:none;filter:none;}'
                + '@media (max-width:640px){' + o + ' .hmis-tl-content{padding:28px 20px 22px 20px;}'
                + o + ' .hmis-tl-heading{font-size:23px;}' + o + ' .hmis-tl-lead{font-size:16px;}'
                + o + ' .hmis-tl-badge-icon{width:72px;height:72px;font-size:30px;}}'
                + '@keyframes hmisTlPulse{0%{box-shadow:0 0 0 0 rgba(220,38,38,0.35);}'
                + '70%{box-shadow:0 0 0 14px rgba(220,38,38,0);}100%{box-shadow:0 0 0 0 rgba(220,38,38,0);}}'
                + '@keyframes hmisTlFade{from{opacity:0;}to{opacity:1;}}'
                + '@keyframes hmisTlPop{from{opacity:0;transform:translateY(12px) scale(.96);}'
                + 'to{opacity:1;transform:none;}}'
                + '@media (prefers-reduced-motion:reduce){' + o + ',' + o + ' .hmis-tl-card,'
                + o + ' .hmis-tl-badge-icon{animation:none;}}';
        document.head.appendChild(style);
    }

    function escapeHtml(text) {
        return String(text).replace(/[&<>"']/g, function (c) {
            return {'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'}[c];
        });
    }

    // The same risk list on both covers.
    function risksHtml() {
        var risks = [
            'Data from one tab can save into the patient, bill or BHT that the other tab opened.',
            'A bill, payment, report or stock change can get wrong values.',
            'Work that you did not save in a tab is lost when you close that tab.'
        ];
        var html = '<div class="hmis-tl-risks">'
                + '<p class="hmis-tl-risks-title"><i class="fa fa-circle-exclamation"></i>'
                + 'Do not work in two tabs at the same time</p><ul>';
        risks.forEach(function (risk) {
            html += '<li><i class="fa fa-xmark"></i><span>' + risk + '</span></li>';
        });
        return html + '</ul></div>';
    }

    function buildCover() {
        var el = document.createElement('div');
        el.id = 'hmisTabLockCover';
        el.className = 'hmis-tl-overlay';
        el.setAttribute('role', 'alertdialog');
        el.setAttribute('aria-modal', 'true');
        el.setAttribute('aria-labelledby', 'hmisTabLockTitle');
        el.innerHTML =
                '<div class="hmis-tl-card">'
                + '<div class="hmis-tl-accent"></div>'
                + '<div class="hmis-tl-content">'
                + '<div class="hmis-tl-badge-icon"><i class="fa fa-window-restore"></i></div>'
                + '<h2 id="hmisTabLockTitle" class="hmis-tl-heading">' + escapeHtml(systemName) + ' is open in another tab</h2>'
                + '<p class="hmis-tl-lead">You opened ' + escapeHtml(systemName) + ' in a different tab or window of this browser. '
                + 'All tabs use the same login, so work in one tab only.</p>'
                + risksHtml()
                + '<div class="hmis-tl-note"><i class="fa fa-triangle-exclamation"></i>'
                + '<span>The data on this page can be old. Check the patient and the bill before you save.</span></div>'
                + '<button type="button" id="hmisTabLockUseHere" class="hmis-tl-btn">'
                + '<i class="fa fa-arrow-right-to-bracket"></i>Use here</button>'
                + '<p class="hmis-tl-foot">When you click Use here, the other tab stops. '
                + 'You can work only when one tab is open.</p>'
                + '</div></div>';
        el.querySelector('#hmisTabLockUseHere').addEventListener('click', function () {
            unlock();
            claim();
        });
        return el;
    }

    // The active tab's cover has no close button: it goes away only when no
    // other tab is open.
    function buildWarning() {
        var el = document.createElement('div');
        el.id = 'hmisTabLockWarning';
        el.className = 'hmis-tl-overlay hmis-tl-danger';
        el.setAttribute('role', 'alertdialog');
        el.setAttribute('aria-modal', 'true');
        el.setAttribute('aria-labelledby', 'hmisTabLockWarningTitle');
        el.setAttribute('aria-live', 'assertive');
        el.innerHTML =
                '<div class="hmis-tl-card">'
                + '<div class="hmis-tl-accent"></div>'
                + '<div class="hmis-tl-content">'
                + '<div class="hmis-tl-badge-icon"><i class="fa fa-triangle-exclamation"></i></div>'
                + '<h2 id="hmisTabLockWarningTitle" class="hmis-tl-heading"></h2>'
                + '<span class="hmis-tl-count"></span>'
                + '<p class="hmis-tl-lead"></p>'
                + risksHtml()
                + '<div class="hmis-tl-note"><i class="fa fa-circle-info"></i>'
                + '<span>When the other tabs close, this page opens again. Your work on this page stays.</span></div>'
                + '<button type="button" id="hmisTabLockCheckAgain" class="hmis-tl-btn">'
                + '<i class="fa fa-rotate-right"></i>Check again</button>'
                + '<p class="hmis-tl-foot">This tab is the active tab.</p>'
                + '</div></div>';
        el.querySelector('#hmisTabLockCheckAgain').addEventListener('click', function () {
            // Ask again: only the tabs that are open now reply.
            recheck();
        });
        return el;
    }

    function updateWarning() {
        var count = countOtherTabs();
        if (locked || count === 0 || !document.body) {
            if (warning && warning.parentNode) {
                warning.parentNode.removeChild(warning);
                // Give focus back to the page, but not when the tab locks:
                // then the lock cover takes focus.
                var previous = focusBeforeWarning;
                focusBeforeWarning = null;
                if (!locked && previous && previous.focus && document.contains(previous)) {
                    previous.focus();
                }
            }
            return;
        }
        addStyles();
        var isNew = !warning || !warning.parentNode;
        if (!warning) {
            warning = buildWarning();
        }
        var one = count === 1;
        warning.querySelector('.hmis-tl-heading').textContent = one
                ? 'Close the other ' + systemName + ' tab'
                : 'Close the other ' + systemName + ' tabs';
        warning.querySelector('.hmis-tl-count').textContent = one
                ? '1 other tab is open'
                : count + ' other tabs are open';
        warning.querySelector('.hmis-tl-lead').textContent =
                systemName + ' is also open in ' + (one ? 'another tab' : 'other tabs') + ' of this browser. '
                + 'All tabs use the same login. You cannot work until you close the other '
                + (one ? 'tab.' : 'tabs.');
        if (isNew) {
            var active = document.activeElement;
            focusBeforeWarning = active && active !== document.body ? active : null;
            document.body.appendChild(warning);
            if (active && active.blur) {
                active.blur();
            }
            focusCoverButton();
        }
    }

    // Put keyboard focus on the button of the cover that shows now.
    function focusCoverButton() {
        var button = null;
        if (locked && cover && cover.parentNode) {
            button = cover.querySelector('#hmisTabLockUseHere');
        } else if (warning && warning.parentNode) {
            button = warning.querySelector('#hmisTabLockCheckAgain');
        }
        if (button) {
            button.focus();
        }
        return button;
    }

    function lock() {
        if (locked) {
            return;
        }
        locked = true;
        stopRecheck();
        otherTabs = {};
        updateWarning();
        addStyles();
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
        var target = event.target;
        return target && ((cover && cover.contains(target)) || (warning && warning.contains(target)));
    }

    function blockWhenLocked(event) {
        if (!isBlocked()) {
            return;
        }
        // Keep keyboard focus in the cover. Each cover has one button, so Tab
        // and Shift+Tab stay on it.
        if (event.type === 'keydown' && event.key === 'Tab') {
            focusCoverButton();
            event.preventDefault();
            event.stopImmediatePropagation();
            return;
        }
        if (!isCoverEvent(event)) {
            event.preventDefault();
            event.stopImmediatePropagation();
        }
    }

    // Stop input in a blocked tab before page handlers see it. "change" stops
    // a file that the user picks in a file dialog that opened before the tab
    // was blocked: the auto upload of p:fileUpload starts on "change" and
    // does not go through PrimeFaces.ajax.Request.send.
    ['keydown', 'keypress', 'click', 'mousedown', 'submit', 'change'].forEach(function (type) {
        window.addEventListener(type, blockWhenLocked, true);
    });

    // Stop PrimeFaces AJAX requests (buttons, p:poll, remote commands) in a
    // blocked tab. PrimeFaces sends each request through Request.send, also a
    // request that waited in the queue, so the check runs when the request
    // goes out. A blocked request is cancelled the PrimeFaces way: an onstart
    // callback that returns false. PrimeFaces then rejects the request's
    // promise and moves the queue on.
    function wrapPrimeFacesAjax() {
        var request = window.PrimeFaces && PrimeFaces.ajax && PrimeFaces.ajax.Request;
        if (!request || typeof request.send !== 'function' || request.send.hmisTabLock) {
            return;
        }
        var original = request.send;
        var cancel = function () {
            return false;
        };
        var wrapped = function (cfg) {
            if (cfg && isBlocked()) {
                // PrimeFaces runs cfg.onstart, then cfg.ext.onstart; the last
                // result counts, so set both.
                cfg.onstart = cancel;
                if (cfg.ext) {
                    cfg.ext = Object.assign({}, cfg.ext, {onstart: cancel});
                }
            }
            return original.apply(this, arguments);
        };
        wrapped.hmisTabLock = true;
        request.send = wrapped;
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
                var replier = secondPart(event.newValue);
                if (recheckTabs) {
                    recheckTabs[replier] = true;
                } else {
                    otherTabs[replier] = true;
                    updateWarning();
                }
            }
        } else if (event.key === GONE_KEY) {
            var gone = firstPart(event.newValue);
            if (gone && recheckTabs) {
                delete recheckTabs[gone];
            }
            if (gone && otherTabs[gone]) {
                delete otherTabs[gone];
                if (recheckTabs && countOtherTabs() === 0) {
                    // Tabs that replied to the check are still open.
                    otherTabs = Object.assign({}, recheckTabs);
                }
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
            addStyles();
            document.body.appendChild(cover);
            focusCoverButton();
        }
        updateWarning();
    });

    claim();
})();
