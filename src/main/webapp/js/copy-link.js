// The post's "Copy link" button (postDetail.jsp): the markup has it hidden, and this script shows it
// only where the browser can write to the clipboard, then copies the post's address (the button's
// data-url) with navigator.clipboard.writeText and says whether it worked in the polite live region
// named by data-status, in the page's language (data-copied, data-failed).
//
// A progressive enhancement, like js/menu.js: without it (JavaScript off, the file missing, an old
// browser, a page served over plain HTTP from another host, where the clipboard is not offered) the
// button stays hidden and the address above it can be selected and copied by hand. Local, external,
// deferred, no library; ViewStructureTest checks how the views load it.
(function () {
  'use strict';

  if (!navigator.clipboard || typeof navigator.clipboard.writeText !== 'function') {
    return;
  }

  // Empties the region first, so that a second click says the same words again
  function say(region, text) {
    region.textContent = '';
    window.setTimeout(function () {
      region.textContent = text;
    }, 100);
  }

  Array.prototype.forEach.call(document.querySelectorAll('button.copy-link[data-url]'), function (button) {
    var region = document.getElementById(button.getAttribute('data-status'));
    if (!region) {
      return;
    }
    button.addEventListener('click', function () {
      navigator.clipboard.writeText(button.getAttribute('data-url')).then(function () {
        say(region, button.getAttribute('data-copied'));
      }, function () {
        // refused: no permission, or the document lost the focus
        say(region, button.getAttribute('data-failed'));
      });
    });
    button.hidden = false;
  });
}());
