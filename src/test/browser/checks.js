// Browser checks of the blog's pages in Chromium, Firefox and WebKit (Safari's engine).
//
// usage: node checks.js [chromium] [firefox] [webkit]      (all three when none is named)
//
// Needs the blog running at BLOG_URL (default http://localhost:8080/blog) on the seed data of
// seed-dev.sql; it adds two posts and a comment as `writer` on its first run. For each engine it
//  - opens the main pages in English and Russian, logged out, as writer and as admin, at 360x740
//    and 1280x800, screenshots each, and fails if a page is wider than the window or axe-core
//    reports a violation;
//  - takes ARIA snapshots (roles and names, as Playwright computes them) of the pages and of five
//    refused forms, and fails on a page without exactly one level-1 heading, without its landmarks,
//    with an unnamed control, or a refused form without its alert tied to the fields;
//  - walks the skip link, the language menu, the phone "Menu" and log-out with the keyboard, and
//    fails if one does not work or a focused element has no visible outline;
//  - checks that js/menu.js closes the menus (a click outside, Escape with the focus back on the
//    summary, one menu opening closes the other) and that with JavaScript off they open and close
//    as plain <details>;
//  - checks the accessible names of the repeated controls (review B13) in the ARIA snapshots, and
//    those of phase 8: the share links, the reading time, the author page's counts and bio, the
//    comment edit form, and the archive's years (the newest open, the shown month's year open);
//  - checks that the reading pages (feed, post, tags, category, archive, about) and only they have the
//    sidebar, a named complementary landmark after the content on a phone and beside it on a desktop;
//  - phase 8 part 3: signs up a member (`reader`) whose comment waits for approval and who asks to
//    become a writer, opens their pages and the admin's moderation queue and writer requests, checks
//    that the waiting comment is shown only to its author and admins, and checks js/copy-link.js
//    (the button shown and copying the address with JavaScript, hidden without it, the live region);
//  - phase 8 part 4: the member likes and saves the first seed post (written in English; the second
//    in Russian), and the checks look at the like and save buttons (aria-pressed and their names),
//    the likes on the post and the cards, the language filter of the feed and the feed in Russian,
//    the member's saved list and writer's (without the member's bookmarks), and press Like and Save
//    for later twice each, checking the state, the number and the saved list after each press;
//  - cloud phase B parts 5 to 7: the security headers on a page, a 404, a redirect and a static file,
//    the static files' Cache-Control, the health checks, and no Content-Security-Policy violation in
//    any page of any check (the securitypolicyviolation event and the engines' console);
// and fails if any request left the machine. Results, screenshots and snapshots are written to
// OUT (default target/browser-checks/); summary.json lists every failure.
'use strict';
const fs = require('fs');
const path = require('path');
const playwright = require('playwright');
const lib = require('./lib');

const { BASE } = lib;
const VIEWPORTS = [[360, 740], [1280, 800]];
const ENGINES = ['chromium', 'firefox', 'webkit'];

function pagesFor(role, slugs) {
  if (role === 'member') {
    // phase 8 part 3: a member whose comment waits for approval, and their writer request
    return {
      post: `/post/${encodeURIComponent(slugs[0])}`,
      authorcomments: `/author/${lib.ACCOUNTS.member[2]}/comments`,
      writerrequest: '/controller?action=writerRequest',
      settings: '/controller?action=settings',
      // phase 8 part 4: the private list of saved posts (S14)
      saved: '/controller?action=saved',
    };
  }
  const p = {
    feed: '/',
    post: `/post/${encodeURIComponent(slugs[0])}`,
    tags: '/tags',
    category: '/category/develop',
    search: '/search?q=a',
    archive: '/archive/2021/12',
    about: '/about',
    author: '/author/writer',
    notfound: '/post/no-such-post/x',
    // phase 8 part 4: the feed in Russian only (S9)
    feedru: '/?lang=ru',
  };
  if (role === 'anon') {
    p.login = '/controller?action=login';
    p.signup = '/controller?action=signUp';
  } else {
    p.settings = '/controller?action=settings';
    p.editor = '/controller?action=writePost';
  }
  if (role === 'writer') {
    // someone else's bookmarks are not in it: writer saved nothing
    p.saved = '/controller?action=saved';
    // the seed's comment 3 is writer's (on the designer's post)
    p.commentedit = '/controller?action=editComment&commentId=3';
  }
  if (role === 'admin') {
    p.adminusers = '/controller?action=adminUsers';
    p.admincategories = '/controller?action=adminCategories';
    p.admintags = '/controller?action=adminTags';
    p.admincomments = '/controller?action=adminComments';
    p.adminwriterrequests = '/controller?action=adminWriterRequests';
  }
  return p;
}

// Review B13: names that say what a repeated control acts on, as the ARIA snapshot of a view shows
// them (role-lang-page: patterns that must all be in it). The seed's first post and its comment are
// writer's.
const NAMES = {
  'writer-ru-post': [/link "Редактировать пост «/, /link "Удалить пост «/, /button "Удалить комментарий пользователя writer, /, /link "Редактировать комментарий пользователя writer, /],
  // phase 8: the share links name the service and the post; the author page has its counts and bio
  'anon-en-post': [/link "Telegram: share the post /, /link "Email: share the post /, /\d+ min read/],
  'anon-ru-post': [/link "Telegram: поделиться постом «/, /link "ВКонтакте: поделиться постом «/, /\d+ минут[аы]? чтения/],
  'anon-en-author': [/list "Posts and comments"/, /listitem: \d+ posts?$/m, /I write about Java/],
  'anon-ru-author': [/list "Посты и комментарии"/, /listitem: \d+ пост/],
  'writer-en-commentedit': [/heading "Edit comment" \[level=1\]/, /textbox "Your comment/, /button "Save"/],
  'admin-en-post': [/A held comment from the browser checks/, /Waiting for approval/, /link "Delete post: /, /button "Delete comment by writer, /, /button "Pin post to the top of the feed: /],
  'admin-ru-post': [/button "Закрепить в начале ленты пост «/],
  'admin-en-adminusers': [/combobox "Role of writer"/, /button "Change role of writer"/, /button "Reset password of writer"/, /button "Delete user writer"/],
  'admin-ru-adminusers': [/combobox "Роль пользователя writer"/, /button "Удалить пользователя writer"/],
  'admin-en-admincategories': [/textbox "English title of develop"/, /textbox "Russian title of develop"/, /button "Rename category Development"/, /button "Delete category Development"/],
  'admin-ru-admincategories': [/button "Переименовать категорию «Разработка»"/, /button "Удалить категорию «Разработка»"/],
  'admin-en-admintags': [/textbox "Title of tag Java"/, /button "Rename tag Java"/, /button "Delete tag Java"/],
  // phase 8 part 3: the moderation queue and the writer requests name the member; the copy button
  // is hidden in the markup, so the snapshot (taken with JavaScript on) shows it, named
  'admin-en-admincomments': [/heading "Waiting comments" \[level=1\]/, /button "Approve comment by reader, /, /button "Delete comment by reader, /, /heading "On the post /],
  'admin-ru-admincomments': [/button "Одобрить комментарий пользователя reader, /, /button "Удалить комментарий пользователя reader, /],
  'admin-en-adminwriterrequests': [/button "Approve the request of reader"/, /textbox "Reason for declining the request of reader \(optional\)"/, /button "Decline the request of reader"/],
  'admin-ru-adminwriterrequests': [/button "Одобрить заявку пользователя reader"/, /button "Отклонить заявку пользователя reader"/],
  'member-en-authorcomments': [/A held comment from the browser checks/, /Waiting for approval/],
  'member-en-writerrequest': [/heading "Become a writer" \[level=1\]/, /heading "Your request" \[level=2\]/, /Waiting/],
  'member-ru-writerrequest': [/heading "Стать автором" \[level=1\]/, /Ожидает/],
  'member-en-settings': [/link "Ask to become a writer"/],
  // phase 8 part 4: the like and save buttons (pressed: the member likes and saved the post), the
  // likes on the post and the cards, the language filter, and the saved list
  'member-en-post': [/A held comment from the browser checks/, /Waiting for approval/, /button "Copy link"/, /status/,
    /button "Like post: [^"]*" \[pressed\]/, /button "Save for later: [^"]*" \[pressed\]/, /\b1 like\b/],
  'member-ru-post': [/Ожидает проверки/, /button "Скопировать ссылку"/, /button "Нравится: пост «[^"]*" \[pressed\]/,
    /button "Сохранить пост «[^"]*" \[pressed\]/, /1 отметка «Нравится»/],
  'writer-en-post': [/link "Edit post: /, /link "Delete post: /, /button "Delete comment by writer, /, /link "Edit comment by writer, /,
    /button "Like post: [^"]*"': Like$/m, /button "Save for later: [^"]*"': Save for later$/m],
  'anon-en-feed': [/navigation "Language of the posts:"/, /link "All"/, /link "Русский"/, /\d+ likes?/],
  'anon-ru-feed': [/navigation "Язык постов:"/, /link "Все"/, /link "English"/, /\d+ отмет(ка|ки|ок) «Нравится»/],
  'anon-en-feedru': [/navigation "Language of the posts:"/, /Очень длинный заголовок/],
  'member-en-saved': [/heading "Saved posts" \[level=1\]/, /Pneumonoultramicroscopicsilicovolcanoconiosis/, /\b1 like\b/],
  'member-ru-saved': [/heading "Сохранённые посты" \[level=1\]/],
};

// Phase 8 part 3: what a page must not show its viewer: someone else's comment waiting for approval,
// and the writer request link for writers
const NOT_SHOWN = {
  'anon-ru-post': [/A held comment from the browser checks/],
  'writer-en-post': [/A held comment from the browser checks/, /Waiting for approval/],
  'writer-en-settings': [/Ask to become a writer/],
  // phase 8 part 4: no buttons for anonymous readers; nobody else's bookmarks; the filter's other language
  'anon-en-post': [/A held comment from the browser checks/, /button "Like post/, /button "Save for later/],
  'writer-en-saved': [/Pneumonoultramicroscopicsilicovolcanoconiosis/],
  'anon-en-feedru': [/Pneumonoultramicroscopicsilicovolcanoconiosis/],
};

// The reading pages with the sidebar, a complementary landmark named in the page's language, whose
// links name the current list (aria-current) and whose counts are said in words
const WITH_SIDEBAR = ['feed', 'feedru', 'post', 'tags', 'category', 'archive', 'about'];
const SIDEBAR_NAMES = { en: /complementary "Browse the blog"/, ru: /complementary "Навигация по блогу"/ };
const SIDEBAR_CONTENT = {
  'en-archive': [/link "December 2021"/, /text: 1 post/],
  'ru-archive': [/link "Декабрь 2021"/, /text: 1 пост/],
  'en-category': [/link "Development"/],
};

// Log-in and sign-up have no header, navbar or footer
const WITHOUT_LAYOUT = ['login', 'signup'];

async function pages(browser, engine, slugs, failures) {
  const shots = lib.mkdir(engine, 'pages');
  const aria = lib.mkdir(engine, 'aria');
  let views = 0;
  for (const role of ['anon', 'writer', 'admin', 'member']) {
    for (const lang of ['en', 'ru']) {
      for (const vp of VIEWPORTS) {
        const ctx = await lib.newContext(browser, vp);
        const page = await ctx.newPage();
        if (role !== 'anon') await lib.login(page, role);
        await page.goto(`${BASE}/controller?language=${lang}`);
        for (const [name, url] of Object.entries(pagesFor(role, slugs))) {
          const view = `${lang}-${role}-${name}-${vp[0]}`;
          try {
            await page.goto(BASE + url);
            await page.waitForLoadState('networkidle');
            views++;
            const { scrollWidth, innerWidth } = await lib.overflow(page);
            if (scrollWidth > innerWidth) failures.push(`${engine} ${view}: ${scrollWidth} px wide in a ${innerWidth}-px window`);
            await lib.shot(page, { path: path.join(shots, view + '.png'), fullPage: true });
            const problems = await lib.ariaSnapshot(page, aria, view, { layout: !WITHOUT_LAYOUT.includes(name) });
            problems.forEach(p => failures.push(`${engine} ${view}: ARIA ${p}`));
            const yaml = fs.readFileSync(path.join(aria, view + '.yml'), 'utf8');
            for (const expected of NAMES[`${role}-${lang}-${name}`] || []) {
              if (!expected.test(yaml)) failures.push(`${engine} ${view}: no control named ${expected}`);
            }
            for (const hidden of NOT_SHOWN[`${role}-${lang}-${name}`] || []) {
              if (hidden.test(yaml)) failures.push(`${engine} ${view}: shows ${hidden}`);
            }
            const hasSidebar = SIDEBAR_NAMES[lang].test(yaml);
            if (hasSidebar !== WITH_SIDEBAR.includes(name)) {
              failures.push(`${engine} ${view}: ${hasSidebar ? 'a sidebar where none belongs' : 'no sidebar'}`);
            }
            for (const expected of SIDEBAR_CONTENT[`${lang}-${name}`] || []) {
              if (!expected.test(yaml)) failures.push(`${engine} ${view}: the sidebar lacks ${expected}`);
            }
            if (WITH_SIDEBAR.includes(name)) {
              // on a phone the sidebar comes after the content, beside it on a wide screen
              const box = await page.evaluate(() => {
                const m = document.querySelector('main').getBoundingClientRect();
                const a = document.querySelector('aside.sidebar').getBoundingClientRect();
                return { mainBottom: m.bottom, mainRight: m.right, asideTop: a.top, asideLeft: a.left };
              });
              const beside = box.asideLeft >= box.mainRight - 1;
              const after = box.asideTop >= box.mainBottom - 1;
              if (vp[0] < 768 ? !after : !beside) failures.push(`${engine} ${view}: sidebar not ${vp[0] < 768 ? 'after' : 'beside'} the content`);
              // phase 8: the archive's months are grouped by year, the newest year open, and on an
              // archive page the year of the month shown too
              const years = await page.evaluate(() => [...document.querySelectorAll('aside details.sidebar-year')].map(d => ({
                open: d.open, current: !!d.querySelector('[aria-current]'),
              })));
              if (years.length < 2) failures.push(`${engine} ${view}: ${years.length} archive years`);
              else if (!years[0].open) failures.push(`${engine} ${view}: the newest archive year is closed`);
              if (years.some(y => y.current && !y.open)) failures.push(`${engine} ${view}: the current month's year is closed`);
              if (name === 'archive' && !years.some(y => y.current)) failures.push(`${engine} ${view}: no archive month marked current`);
            }
            // axe on a reloaded page: in Playwright 1.65.1's Firefox, axe.run() and an ARIA snapshot
            // in one document crash the page when it has an element named by aria-labelledby (as a
            // post's comment section is), whichever runs first; each alone works. Reproduced on a
            // one-line page without the blog, so it is the tools, not the page.
            await page.reload();
            await page.waitForLoadState('networkidle');
            for (const v of await lib.axe(page)) {
              failures.push(`${engine} ${view}: axe ${v.id} (${v.impact}) ${v.help}: ${v.nodes.join(', ')}`);
            }
          } catch (e) {
            failures.push(`${engine} ${view}: ${e.message.split('\n')[0]}`);
          }
        }
        await ctx.close();
      }
    }
  }
  return views;
}

// The refused forms, each produced by `submit` (in a context logged out or logged in as writer):
// the message is an alert, and the fields name it in aria-describedby
function refusedForms(slugs) {
  return [
    { name: 'login-failed', form: 'login', fields: ['email', 'passwd'], as: 'anon', async submit(page) {
      await page.goto(`${BASE}/controller?action=login`);
      await page.fill('#email', lib.ACCOUNTS.writer[0]);
      await page.fill('#passwd', 'wrong');
      await lib.submit(page, 'form [type=submit]');
    } },
    { name: 'signup-mismatch', form: 'signup', fields: ['passwordRepeat'], as: 'anon', async submit(page) {
      await page.goto(`${BASE}/controller?action=signUp`);
      await page.fill('#email', 'new@example.com');
      await page.fill('#login', 'newbie');
      await page.fill('#passwd', 'one-password');
      await page.fill('#passwordRepeat', 'another');
      await lib.submit(page, 'form [type=submit]');
    } },
    { name: 'comment-empty', form: 'comment', fields: ['comment-content'], as: 'writer', async submit(page) {
      await page.goto(`${BASE}/post/${encodeURIComponent(slugs[0])}`);
      await page.fill('#comment-content', '   ');
      await lib.submit(page, 'form.stacked-form [type=submit]');
    } },
    { name: 'comment-edit-empty', form: 'comment', fields: ['comment-content'], as: 'writer', async submit(page) {
      await page.goto(`${BASE}/controller?action=editComment&commentId=3`);
      await page.fill('#comment-content', '   ');
      await lib.submit(page, 'form.stacked-form [type=submit]');
    } },
    { name: 'editor-title-taken', form: 'editor', fields: ['title'], as: 'writer', async submit(page) {
      await page.goto(`${BASE}/controller?action=writePost`);
      await page.fill('#title', lib.SEED_POSTS[0].title);
      await lib.submit(page, 'form.post-write [type=submit]');
    } },
    { name: 'settings-wrong-password', form: 'password', fields: ['currentPassword', 'newPassword', 'passwordRepeat'], as: 'writer', async submit(page) {
      await page.goto(`${BASE}/controller?action=settings`);
      await page.fill('#currentPassword', 'wrong');
      await page.fill('#newPassword', 'x1');
      await page.fill('#passwordRepeat', 'x1');
      await lib.submit(page, '#passwordRepeat >> xpath=ancestor::form//*[@type="submit"]');
    } },
  ];
}

async function forms(browser, engine, slugs, failures) {
  const dir = lib.mkdir(engine, 'forms');
  const results = [];
  const pages = {};
  for (const as of ['anon', 'writer']) {
    const ctx = await lib.newContext(browser, [360, 740]);
    pages[as] = await ctx.newPage();
    if (as !== 'anon') await lib.login(pages[as], as);
  }
  for (const f of refusedForms(slugs)) {
    const page = pages[f.as];
    const id = `${f.form}-error`;
    const problems = [];
    let text = '';
    let described = [];
    try {
      await f.submit(page);
      await lib.shot(page, { path: path.join(dir, f.name + '.png'), fullPage: true });
      const info = await page.evaluate(i => {
        const err = document.getElementById(i);
        return {
          role: err ? err.getAttribute('role') : null,
          text: err ? err.innerText.trim() : '',
          described: [...document.querySelectorAll(`[aria-describedby~="${i}"][aria-invalid="true"]`)].map(e => e.id),
        };
      }, id);
      ({ text, described } = info);
      if (info.role !== 'alert') problems.push(`no role="alert" message #${id}`);
      for (const field of f.fields) if (!described.includes(field)) problems.push(`#${field} not tied to the message`);
      const yaml = await page.locator('body').ariaSnapshot();
      fs.writeFileSync(path.join(dir, f.name + '.yml'), yaml + '\n');
      if (!/^\s*- '?alert\b/m.test(yaml)) problems.push('no alert in the ARIA snapshot');
      const { scrollWidth, innerWidth } = await lib.overflow(page);
      if (scrollWidth > innerWidth) problems.push(`${scrollWidth} px wide`);
      // axe on a new copy of the refused form (see pages())
      await f.submit(page);
      for (const v of await lib.axe(page)) problems.push(`axe ${v.id}: ${v.nodes.join(', ')}`);
    } catch (e) {
      problems.push(e.message.split('\n')[0]);
    }
    problems.forEach(p => failures.push(`${engine} form ${f.name}: ${p}`));
    results.push(`${f.name}: "${text}" tied to ${described.join(', ')}${problems.length ? ' -- ' + problems.join('; ') : ''}`);
  }
  for (const page of Object.values(pages)) await page.context().close();
  return results;
}

async function focused(page) {
  return page.evaluate(() => {
    const el = document.activeElement;
    if (!el || el === document.body) return { name: 'body', tag: 'body', cls: '', outline: false };
    const cs = getComputedStyle(el);
    const r = el.getBoundingClientRect();
    return {
      tag: el.tagName.toLowerCase(),
      cls: String(el.className || '').split(' ')[0],
      id: el.id,
      name: `${el.tagName.toLowerCase()}.${String(el.className || '').split(' ')[0]} "${(el.innerText || el.value || el.getAttribute('aria-label') || '').trim().slice(0, 30)}"`,
      outline: cs.outlineStyle !== 'none' && parseFloat(cs.outlineWidth) >= 2,
      outlineText: `${cs.outlineWidth} ${cs.outlineStyle} ${cs.outlineColor}`,
      onScreen: r.width > 0 && r.height > 0 && r.bottom > 0 && r.top < innerHeight,
    };
  });
}

// Walks the keyboard through the skip link, the language menu, the navbar (opening "Menu" on a
// phone) and log-out, logged out and as writer, at both widths
async function keyboard(browser, engine, failures) {
  const dir = lib.mkdir(engine, 'keyboard');
  const log = [];
  for (const vp of VIEWPORTS) {
    for (const loggedIn of [false, true]) {
      const label = `${vp[0]}-${loggedIn ? 'writer' : 'anon'}`;
      const fail = msg => { failures.push(`${engine} keyboard ${label}: ${msg}`); log.push(`${label}: FAIL ${msg}`); };
      const ctx = await lib.newContext(browser, vp);
      const page = await ctx.newPage();
      async function tab() {
        await page.keyboard.press('Tab');
        const f = await focused(page);
        log.push(`${label}: Tab -> ${f.name} | outline ${f.outline ? f.outlineText : 'NONE'} | on screen ${f.onScreen}`);
        if (f.tag !== 'body' && !f.outline) fail(`${f.name} has no visible focus outline`);
        return f;
      }
      async function tabUntil(test, what, max = 40) {
        for (let i = 0; i < max; i++) {
          const f = await tab();
          if (test(f)) return f;
        }
        throw new Error(`${what} never got the focus`);
      }
      try {
        if (loggedIn) await lib.login(page, 'writer');
        await page.goto(`${BASE}/tags`);
        const first = await tab();
        if (first.cls !== 'skip-link') fail(`the first Tab reached ${first.name}, not the skip link`);
        await lib.shot(page, { path: path.join(dir, `${label}-skiplink.png`) });
        await page.keyboard.press('Enter');
        const afterSkip = await focused(page);
        log.push(`${label}: Enter on the skip link -> focus ${afterSkip.name} #${afterSkip.id}`);
        if (afterSkip.id !== 'main') fail(`Enter on the skip link left the focus on ${afterSkip.name}`);

        await page.goto(`${BASE}/tags`);
        await tabUntil(f => f.cls === 'language-toggle', 'the language menu');
        await page.keyboard.press('Enter');
        if (!await page.evaluate(() => document.querySelector('.language-menu').open)) fail('Enter did not open the language menu');
        await tab();
        await lib.shot(page, { path: path.join(dir, `${label}-language-open.png`) });
        const toRussian = await tab();
        const href = await page.evaluate(() => document.activeElement.getAttribute('href') || '');
        if (!href.includes('language=ru')) fail(`the second link of the language menu is ${toRussian.name}`);
        await Promise.all([page.waitForNavigation(), page.keyboard.press('Enter')]);
        const lang = await page.getAttribute('html', 'lang');
        log.push(`${label}: Enter on ${href} -> ${page.url().split('/blog')[1]}, <html lang="${lang}">`);
        if (lang !== 'ru' || !page.url().endsWith('/blog/tags')) fail(`the language link led to ${page.url()} in "${lang}"`);

        if (vp[0] < 768) {
          await tabUntil(f => f.cls === 'nav-toggle-button', '"Menu"');
          const before = await page.isVisible('.nav-items');
          await page.keyboard.press(' ');
          const after = await page.isVisible('.nav-items');
          log.push(`${label}: Space on Menu -> items visible before ${before}, after ${after}`);
          if (before || !after) fail(`"Menu" did not collapse and open the items (before ${before}, after ${after})`);
        }
        // on through the navbar to the page's content
        let f;
        let n = 0;
        do {
          f = await tab();
          n++;
        } while (f.tag !== 'main' && f.cls !== 'post-tag-link' && n < 30);
        if (n >= 30) fail('Tab never left the navbar');
        await lib.shot(page, { path: path.join(dir, `${label}-after-nav.png`) });

        if (loggedIn) {
          await page.goto(`${BASE}/tags`);
          if (vp[0] < 768) {
            await tabUntil(x => x.cls === 'nav-toggle-button', '"Menu"');
            await page.keyboard.press('Enter');
          }
          await tabUntil(x => x.tag === 'button' && x.cls === 'nav-link', 'log-out');
          await lib.shot(page, { path: path.join(dir, `${label}-logout-focus.png`) });
          await Promise.all([page.waitForNavigation(), page.keyboard.press('Enter')]);
          const out = await page.locator('a.nav-link[href*="action=login"]').count() > 0;
          log.push(`${label}: Enter on log-out -> ${page.url().split('/blog')[1]}, log-in link ${out}`);
          if (!out) fail('Enter on log-out did not log out');
        }
      } catch (e) {
        fail(e.message.split('\n')[0]);
      }
      await ctx.close();
    }
  }
  fs.writeFileSync(path.join(dir, 'keyboard.txt'), log.join('\n') + '\n');
  return log.filter(l => !l.includes(': Tab -> '));
}

// js/menu.js: with JavaScript on, a click outside an open menu closes it, Escape closes it and puts
// the focus on its summary, and opening one menu closes the other; with JavaScript off, the menus
// are plain <details> that open and close with a click on their summary, as before the script
async function menus(browser, engine, failures) {
  const log = [];
  for (const js of [true, false]) {
    for (const vp of VIEWPORTS) {
      const label = `${vp[0]}-js-${js ? 'on' : 'off'}`;
      const fail = msg => { failures.push(`${engine} menus ${label}: ${msg}`); log.push(`${label}: FAIL ${msg}`); };
      const ok = msg => log.push(`${label}: ${msg}`);
      const ctx = await lib.newContext(browser, vp, { javaScriptEnabled: js });
      const page = await ctx.newPage();
      const isOpen = sel => page.evaluate(s => document.querySelector(s).open, sel);
      const focusedClass = () => page.evaluate(() => String(document.activeElement.className || ''));
      // a click on the page's heading, outside both menus
      const clickOutside = async () => {
        const box = await page.locator('main h1').boundingBox();
        await page.mouse.click(box.x + 4, box.y + box.height / 2);
      };
      try {
        await page.goto(`${BASE}/tags`);
        const scripts = await page.evaluate(() => [...document.scripts].map(x => x.getAttribute('src') + (x.defer ? ' defer' : '')));
        ok(`scripts: ${scripts.join(', ')}`);

        await page.click('.language-toggle');
        if (!await isOpen('.language-menu')) fail('a click did not open the language menu');
        await clickOutside();
        const afterOutside = await isOpen('.language-menu');
        ok(`language menu after a click outside: ${afterOutside ? 'open' : 'closed'}`);
        if (js && afterOutside) fail('a click outside did not close the language menu');
        if (!js && !afterOutside) fail('without JavaScript a click outside closed the language menu');
        if (afterOutside) await page.click('.language-toggle');
        if (await isOpen('.language-menu')) fail('a click on the summary did not close the language menu');

        await page.focus('.language-toggle');
        await page.keyboard.press('Enter');
        if (!await isOpen('.language-menu')) fail('Enter did not open the language menu');
        await page.keyboard.press('Tab');
        await page.keyboard.press('Escape');
        const afterEscape = await isOpen('.language-menu');
        const focus = await focusedClass();
        ok(`language menu after Escape: ${afterEscape ? 'open' : 'closed'}, focus on ${focus}`);
        if (js && (afterEscape || !focus.includes('language-toggle'))) fail(`Escape left the menu ${afterEscape ? 'open' : 'closed'} and the focus on "${focus}"`);
        if (afterEscape) await page.click('.language-toggle');
        await lib.shot(page, { path: path.join(lib.mkdir(engine, 'menus'), `${label}-closed.png`) });

        if (vp[0] < 768) {
          await page.click('.nav-toggle-button');
          if (!await isOpen('.nav-toggle') || !await page.isVisible('.nav-items')) fail('a tap did not open "Menu"');
          // the search field is shown by the menu, outside its <details>: a tap on it keeps the menu open
          await page.click('#nav-search-text');
          if (!await isOpen('.nav-toggle')) fail('a tap on the search field closed "Menu"');
          await page.click('.language-toggle');
          const both = [await isOpen('.nav-toggle'), await isOpen('.language-menu')];
          ok(`"Menu" open, then the language menu opened: Menu ${both[0] ? 'open' : 'closed'}, language ${both[1] ? 'open' : 'closed'}`);
          if (!both[1]) fail('the language menu did not open');
          if (js && both[0]) fail('opening the language menu did not close "Menu"');
          if (!js && !both[0]) fail('without JavaScript opening the language menu closed "Menu"');
          await lib.shot(page, { path: path.join(lib.mkdir(engine, 'menus'), `${label}-both.png`) });
          if (!both[0]) await page.click('.nav-toggle-button');
          else if (both[1]) await page.click('.language-toggle');
          const other = [await isOpen('.nav-toggle'), await isOpen('.language-menu')];
          if (js && (!other[0] || other[1])) fail(`opening "Menu" did not close the language menu (Menu ${other[0]}, language ${other[1]})`);
          if (!other[0]) await page.click('.nav-toggle-button');
          await clickOutside();
          const menuAfterOutside = await isOpen('.nav-toggle');
          ok(`"Menu" after a tap outside: ${menuAfterOutside ? 'open' : 'closed'}`);
          if (js && menuAfterOutside) fail('a tap outside did not close "Menu"');
          if (!js && !menuAfterOutside) fail('without JavaScript a tap outside closed "Menu"');
          if (menuAfterOutside) await page.click('.nav-toggle-button');
          if (await isOpen('.nav-toggle') || await page.isVisible('.nav-items')) fail('a tap on "Menu" did not close it');
          if (js) {
            await page.focus('.nav-toggle-button');
            await page.keyboard.press('Enter');
            await page.keyboard.press('Tab');
            await page.keyboard.press('Escape');
            const f = await focusedClass();
            ok(`"Menu" after Escape: ${await isOpen('.nav-toggle') ? 'open' : 'closed'}, focus on ${f}`);
            if (await isOpen('.nav-toggle') || !f.includes('nav-toggle-button')) fail('Escape did not close "Menu" and focus its summary');
          }
        }

        // a link in an open menu still works
        await page.click('.language-toggle');
        await Promise.all([page.waitForNavigation(), page.click('.language-link[href*="language=ru"]')]);
        const lang = await page.getAttribute('html', 'lang');
        ok(`the Russian link -> ${page.url().split('/blog')[1]}, <html lang="${lang}">`);
        if (lang !== 'ru' || !page.url().endsWith('/blog/tags')) fail(`the Russian link led to ${page.url()} in "${lang}"`);
      } catch (e) {
        fail(e.message.split('\n')[0]);
      }
      await ctx.close();
    }
  }
  fs.writeFileSync(path.join(lib.mkdir(engine, 'menus'), 'menus.txt'), log.join('\n') + '\n');
  return log;
}

// js/copy-link.js (phase 8 part 3): with JavaScript on, the post's "Copy link" button is shown and
// copies the post's absolute address (navigator.clipboard.writeText, replaced by a recorder so that
// every engine can be checked without clipboard permissions), and the live region says so, also when
// the copy is refused; with JavaScript off the button stays hidden and the address remains. In
// Chromium the real clipboard is read back too.
async function copyLink(browser, engine, slugs, failures) {
  const log = [];
  const postPath = `/post/${encodeURIComponent(slugs[0])}`;
  const address = BASE + postPath;
  const cases = [
    { label: 'en-js-on', js: true, lang: 'en', stub: 'resolve', expect: 'Link copied.' },
    { label: 'ru-js-on', js: true, lang: 'ru', stub: 'resolve', expect: 'Ссылка скопирована.' },
    { label: 'en-refused', js: true, lang: 'en', stub: 'reject', expect: 'The link could not be copied: select the address above and copy it.' },
    { label: 'en-js-off', js: false, lang: 'en' },
  ];
  if (engine === 'chromium') cases.push({ label: 'en-real-clipboard', js: true, lang: 'en', real: true, expect: 'Link copied.' });
  for (const c of cases) {
    const fail = msg => { failures.push(`${engine} copy link ${c.label}: ${msg}`); log.push(`${c.label}: FAIL ${msg}`); };
    const options = { javaScriptEnabled: c.js };
    if (c.real) options.permissions = ['clipboard-read', 'clipboard-write'];
    const ctx = await lib.newContext(browser, [360, 740], options);
    if (c.stub) {
      await ctx.addInitScript(mode => {
        window.__copied = [];
        Object.defineProperty(navigator, 'clipboard', {
          configurable: true,
          value: { writeText: text => { window.__copied.push(text); return mode === 'resolve' ? Promise.resolve() : Promise.reject(new Error('denied')); } },
        });
      }, c.stub);
    }
    const page = await ctx.newPage();
    try {
      await page.goto(`${BASE}/controller?language=${c.lang}`);
      await page.goto(BASE + postPath);
      const visible = await page.isVisible('button.copy-link');
      const permalink = await page.getAttribute('.permalink-url', 'href');
      if (permalink !== address) fail(`the address shown is ${permalink}`);
      if (!c.js) {
        log.push(`${c.label}: button ${visible ? 'visible' : 'hidden'}, address ${permalink}`);
        if (visible) fail('the button is shown without JavaScript');
      } else {
        if (!visible) fail('the button is not shown');
        await page.click('button.copy-link');
        await page.waitForFunction(() => document.getElementById('copy-status').textContent !== '', null, { timeout: 5000 });
        const said = (await page.textContent('#copy-status')).trim();
        const role = await page.getAttribute('#copy-status', 'role');
        let copied;
        if (c.real) copied = await page.evaluate(() => navigator.clipboard.readText());
        else copied = (await page.evaluate(() => window.__copied))[0];
        log.push(`${c.label}: copied ${copied}; the ${role} region says "${said}"`);
        if (said !== c.expect) fail(`the live region says "${said}"`);
        if (role !== 'status') fail(`the region's role is ${role}`);
        if (copied !== address) fail(`copied ${copied}, not ${address}`);
        await lib.shot(page, { path: path.join(lib.mkdir(engine, 'copy-link'), `${c.label}.png`) });
      }
    } catch (e) {
      fail(e.message.split('\n')[0]);
    }
    await ctx.close();
  }
  fs.writeFileSync(path.join(lib.mkdir(engine, 'copy-link'), 'copy-link.txt'), log.join('\n') + '\n');
  return log;
}

// Phase 8 part 4 (S14): the member presses Like and Save for later on the second seed post and
// presses them again; each press is a POST that comes back to the post's buttons (#reactions) with
// aria-pressed and the number of likes changed, and the saved list gains the post and loses it again
async function reactions(browser, engine, slugs, failures) {
  const log = [];
  const ctx = await lib.newContext(browser, [360, 740]);
  const page = await ctx.newPage();
  const fail = msg => { failures.push(`${engine} reactions: ${msg}`); log.push(`FAIL ${msg}`); };
  const likes = async () => Number((await page.textContent('#reactions .post-like-count')).match(/\d+/)[0]);
  const pressed = async label => page.getAttribute(`button[aria-label^="${label}"]`, 'aria-pressed');
  const saved = async () => {
    await page.goto(`${BASE}/controller?action=saved`);
    return (await page.content()).includes(lib.SEED_POSTS[1].title.slice(0, 20));
  };
  try {
    await lib.login(page, 'member');
    const postUrl = `${BASE}/post/${encodeURIComponent(slugs[1])}`;
    await page.goto(postUrl);
    const before = await likes();
    for (const [label, state] of [['Like post: ', 'true'], ['Like post: ', 'false']]) {
      await lib.submit(page, `button[aria-label^="${label}"]`);
      if (!page.url().endsWith('#reactions')) fail(`after pressing ${label} at ${page.url()}`);
      if ((await pressed(label)) !== state) fail(`${label} aria-pressed is not ${state}`);
      const count = await likes();
      if (count !== before + (state === 'true' ? 1 : 0)) fail(`${count} likes after pressing ${label} (${state})`);
      log.push(`${label.trim()} pressed=${state}: ${count} likes`);
      if (state === 'true') await lib.shot(page, { path: path.join(lib.mkdir(engine, 'reactions'), 'liked.png') });
    }
    await lib.submit(page, 'button[aria-label^="Save for later: "]');
    if ((await pressed('Save for later: ')) !== 'true') fail('Save for later is not pressed');
    if (!(await saved())) fail('the saved post is not in the saved list');
    await page.goto(postUrl);
    await lib.submit(page, 'button[aria-label^="Save for later: "]');
    if ((await pressed('Save for later: ')) !== 'false') fail('Save for later is still pressed');
    if (await saved()) fail('the unsaved post is still in the saved list');
    log.push('saved and unsaved: the list followed');
  } catch (e) {
    fail(e.message.split('\n')[0]);
  }
  await ctx.close();
  fs.writeFileSync(path.join(lib.mkdir(engine, 'reactions'), 'reactions.txt'), log.join('\n') + '\n');
  return log;
}

// Snapshots that differ between engines (the same page, the same data)
function compareAria(engines) {
  if (engines.length < 2) return [];
  const differ = [];
  const [first, ...others] = engines;
  const dir = e => path.join(lib.OUT, e, 'aria');
  for (const file of fs.readdirSync(dir(first)).sort()) {
    const a = fs.readFileSync(path.join(dir(first), file), 'utf8');
    for (const o of others) {
      const p = path.join(dir(o), file);
      if (!fs.existsSync(p) || fs.readFileSync(p, 'utf8') !== a) differ.push(`${file}: ${first} and ${o} differ`);
    }
  }
  return differ;
}

// Cloud phase B parts 5 to 7: what the server sends, as each engine receives it
const POLICY = "default-src 'self'; img-src 'self' https:; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'";
async function headers(browser, engine, failures) {
  const ctx = await lib.newContext(browser, [1280, 800]);
  const page = await ctx.newPage();
  const log = [];
  const fail = msg => { failures.push(`${engine} headers ${msg}`); log.push(`FAIL ${msg}`); };
  try {
    const secure = BASE.startsWith('https:');
    const responses = {
      page: await page.goto(`${BASE}/tags`),
      notfound: await page.goto(`${BASE}/post/no-such-post/x`),
      css: await page.goto(`${BASE}/css/main.css`),
      live: await page.request.get(`${BASE}/health/live`),
      ready: await page.request.get(`${BASE}/health/ready`),
    };
    // a redirect (an old address, 301) as the browser's request sees it
    const redirect = await page.request.get(`${BASE}/controller?action=tags`, { maxRedirects: 0 });
    const all = { ...responses, redirect };
    for (const [name, res] of Object.entries(all)) {
      const h = res.headers();
      if (h['content-security-policy'] !== POLICY) fail(`${name}: Content-Security-Policy ${h['content-security-policy']}`);
      if (h['x-content-type-options'] !== 'nosniff') fail(`${name}: X-Content-Type-Options ${h['x-content-type-options']}`);
      if (h['referrer-policy'] !== 'strict-origin-when-cross-origin') fail(`${name}: Referrer-Policy ${h['referrer-policy']}`);
      if (secure !== ('strict-transport-security' in h)) fail(`${name}: Strict-Transport-Security ${h['strict-transport-security']}`);
      if ('set-cookie' in h) fail(`${name}: sets a cookie`);
      log.push(`${name}: ${res.status()} ${h['cache-control'] || '-'}`);
    }
    if (responses.page.status() !== 200 || responses.notfound.status() !== 404 || redirect.status() !== 301) {
      fail(`statuses ${responses.page.status()}, ${responses.notfound.status()}, ${redirect.status()}`);
    }
    if (responses.css.headers()['cache-control'] !== 'public, max-age=86400') fail(`css: Cache-Control ${responses.css.headers()['cache-control']}`);
    for (const name of ['page', 'notfound', 'redirect', 'live', 'ready']) {
      if (/public|max-age/.test(all[name].headers()['cache-control'] || '')) fail(`${name} may be cached publicly`);
    }
    if (responses.live.status() !== 200 || (await responses.live.text()) !== 'live\n') fail('/health/live');
    if (responses.ready.status() !== 200 || (await responses.ready.text()) !== 'ready\n') fail('/health/ready');
  } catch (e) {
    fail(e.message.split('\n')[0]);
  }
  await ctx.close();
  return log;
}

async function main() {
  const named = process.argv.slice(2).filter(a => ENGINES.includes(a));
  const engines = named.length ? named : ENGINES;
  const failures = [];
  const summary = { base: BASE, engines: {}, failures };
  let slugs;
  for (const engine of engines) {
    const browser = await playwright[engine].launch();
    const version = browser.version();
    if (!slugs) slugs = await lib.seed(browser);
    const before = failures.length;
    const views = await pages(browser, engine, slugs, failures);
    const formResults = await forms(browser, engine, slugs, failures);
    const keys = await keyboard(browser, engine, failures);
    const menuLog = await menus(browser, engine, failures);
    const copyLog = await copyLink(browser, engine, slugs, failures);
    const reactionLog = await reactions(browser, engine, slugs, failures);
    const headerLog = await headers(browser, engine, failures);
    await browser.close();
    summary.engines[engine] = { version, views, failures: failures.length - before, forms: formResults, keyboard: keys, menus: menuLog, copyLink: copyLog, reactions: reactionLog, headers: headerLog };
    console.log(`${engine} ${version}: ${views} page views, ${failures.length - before} failures`);
  }
  summary.external = [...lib.external];
  summary.external.forEach(u => failures.push(`request left the machine: ${u}`));
  summary.cspViolations = [...lib.cspViolations];
  summary.cspViolations.forEach(v => failures.push(`Content-Security-Policy violation: ${v}`));
  summary.ariaDifferences = compareAria(engines);
  fs.writeFileSync(path.join(lib.mkdir(), 'summary.json'), JSON.stringify(summary, null, 2) + '\n');
  console.log(`${summary.ariaDifferences.length} ARIA snapshots differ between engines`);
  console.log(`${summary.cspViolations.length} Content-Security-Policy violations`);
  failures.forEach(f => console.log('FAIL ' + f));
  console.log(failures.length ? `${failures.length} failures (see ${lib.OUT}/summary.json)` : 'all checks passed');
  process.exitCode = failures.length ? 1 : 0;
}

main().catch(e => { console.error(e); process.exitCode = 2; });
