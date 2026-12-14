// Closes the two menus, the language menu and the phone "Menu" (both <details>), the way menus
// usually close: a click or tap outside an open menu closes it, Escape closes it and puts the focus
// back on its <summary>, and opening one closes the other.
//
// A progressive enhancement, loaded by every page: without it (JavaScript off, the file missing)
// the <details> still open and close with a click, a tap, Enter or Space, as they did before it.
// Every script (this one and js/copy-link.js) is local, external, loaded with defer and optional
// (no inline script, no on... attributes; ViewStructureTest checks the views and the list).
(function () {
  'use strict';

  var MENUS = 'details.language-menu, details.nav-toggle';

  function menus() {
    return Array.prototype.slice.call(document.querySelectorAll(MENUS));
  }

  // What belongs to a menu: the phone menu's items are not inside its <details> but next to it in
  // the navbar (main.css shows them while it is open), so a tap on the search field is inside it
  function area(menu) {
    return (menu.classList.contains('nav-toggle') && menu.closest('.nav-bar')) || menu;
  }

  // Opening one menu closes the other ("toggle" does not bubble, so it is caught on its way down)
  document.addEventListener('toggle', function (event) {
    var opened = event.target;
    if (!opened.open || !opened.matches || !opened.matches(MENUS)) {
      return;
    }
    menus().forEach(function (menu) {
      if (menu !== opened && menu.open) {
        menu.open = false;
      }
    });
  }, true);

  // pointerdown rather than click: Safari on iOS sends no click for a tap on plain text
  document.addEventListener('pointerdown', function (event) {
    menus().forEach(function (menu) {
      if (menu.open && !area(menu).contains(event.target)) {
        menu.open = false;
      }
    });
  });

  document.addEventListener('keydown', function (event) {
    if (event.key !== 'Escape') {
      return;
    }
    menus().forEach(function (menu) {
      if (menu.open) {
        menu.open = false;
        menu.querySelector('summary').focus();
      }
    });
  });
}());
