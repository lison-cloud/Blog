// Shared helpers of the browser checks (checks.js): the blog's address, the output directory,
// log-in, axe-core, the request log and the seed posts.
'use strict';
const fs = require('fs');
const path = require('path');

const BASE = (process.env.BLOG_URL || 'http://localhost:8080/blog').replace(/\/$/, '');
const OUT = process.env.OUT || path.join(__dirname, '..', '..', '..', 'target', 'browser-checks');
const AXE = require.resolve('axe-core/axe.min.js');
// The rule sets phase 5 checked: WCAG 2.0, 2.1 and 2.2 A and AA, and axe's best practices
const AXE_TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'];

// Development accounts of seed-dev.sql (passwords are <login>-dev)
const ACCOUNTS = {
  writer: ['writer@example.com', 'writer-dev'],
  admin: ['noadmin@yandex.com', 'admin-dev'],
  // a member the checks sign up on their first run (role user), whose comment waits for approval
  // and who has a waiting request to become a writer (phase 8 part 3)
  member: ['reader@example.com', 'reader-dev', 'reader'],
};

// The member's comment on the first seed post, which only they and admins see until it is approved
const HELD_COMMENT = 'A held comment from the browser checks';

// The test post's image is answered by the browser itself, so nothing leaves the machine; every
// other request to a host other than the blog's is recorded as external
const IMAGE_HOST = 'img.test';
const external = new Set();

function mkdir(...parts) {
  const dir = path.join(OUT, ...parts);
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}

let widePngCache;
async function widePng(browser) {
  if (!widePngCache) {
    const page = await browser.newPage({ viewport: { width: 1600, height: 300 } });
    await page.setContent('<body style="margin:0;background:linear-gradient(90deg,#c33,#33c)"></body>');
    widePngCache = await page.screenshot();
    await page.close();
  }
  return widePngCache;
}

// A context with this window size; options go to browser.newContext (e.g. javaScriptEnabled: false)
async function newContext(browser, [width, height], options = {}) {
  const png = await widePng(browser);
  const ctx = await browser.newContext({ ...options, viewport: { width, height } });
  const blogHost = new URL(BASE).hostname;
  await ctx.route(`https://${IMAGE_HOST}/**`, r => r.fulfill({ body: png, contentType: 'image/png' }));
  ctx.on('request', req => {
    const u = new URL(req.url());
    if (u.protocol !== 'data:' && ![blogHost, 'localhost', '127.0.0.1', IMAGE_HOST].includes(u.hostname)) {
      external.add(req.url());
    }
  });
  return ctx;
}

// Clicks something that submits a form or follows a link, and waits for the next page
async function submit(page, selector) {
  await Promise.all([page.waitForNavigation(), page.click(selector)]);
}

async function login(page, role) {
  await page.goto(`${BASE}/controller?action=login`);
  await page.fill('#email', ACCOUNTS[role][0]);
  await page.fill('#passwd', ACCOUNTS[role][1]);
  await submit(page, 'form [type=submit]');
}

async function axe(page) {
  await page.addScriptTag({ path: AXE });
  const tags = AXE_TAGS;
  const res = await page.evaluate(t => window.axe.run(document, { runOnly: t }), tags);
  return res.violations.map(v => ({
    id: v.id,
    impact: v.impact,
    help: v.help,
    nodes: v.nodes.slice(0, 4).map(n => n.target.join(' ')),
  }));
}

async function overflow(page) {
  return page.evaluate(() => ({ scrollWidth: document.documentElement.scrollWidth, innerWidth: window.innerWidth }));
}

// Checks of an ARIA snapshot (Playwright's YAML of roles and names): one level-1 heading, the
// landmarks, and no link, button or field without a name
function ariaProblems(yaml, { layout = true } = {}) {
  const problems = [];
  // a line with a colon or quote in its name is quoted: - 'heading "A: b" [level=1]'
  const h1 = (yaml.match(/- '?heading .*\[level=1\]/g) || []).length;
  if (h1 !== 1) problems.push(`${h1} level-1 headings`);
  const landmarks = layout ? ['banner', 'navigation', 'main', 'contentinfo'] : ['main'];
  for (const l of landmarks) {
    if (!new RegExp(`^\\s*- '?${l}\\b`, 'm').test(yaml)) problems.push(`no ${l} landmark`);
  }
  for (const line of yaml.split('\n')) {
    if (/^\s*- '?(link|button|textbox|searchbox|combobox|checkbox|radio)\s*(\[[^\]]*\])?\s*:?\s*$/.test(line)) {
      problems.push(`unnamed control: ${line.trim()}`);
    }
  }
  return problems;
}

async function ariaSnapshot(page, dir, name, options) {
  const yaml = await page.locator('body').ariaSnapshot();
  fs.writeFileSync(path.join(dir, name + '.yml'), yaml + '\n');
  return ariaProblems(yaml, options);
}

// Posts that stress the layout: an unbroken title, word, link and tag, a long code line, an image
// 1,600 px wide, and a Cyrillic post; and a comment with a long word. Written once, by `writer`, and
// found again by their titles on later runs.
const SEED_POSTS = [
  {
    title: 'Pneumonoultramicroscopicsilicovolcanoconiosis_unbroken_title_for_overflow1',
    lang: 'en',
    tag: 'averyveryverylongtagnamewithoutanyspacesatallforoverflowtesting short',
    content: [
      'A paragraph with an unbroken word: Pneumonoultramicroscopicsilicovolcanoconiosisxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx and a long link https://example.org/a/very/long/path/without/any/spaces/that/goes/on/and/on/and/on.',
      '',
      '```',
      'public static void main(String[] args) { System.out.println("a very long line of code that should scroll inside its own box and never widen the page"); }',
      '```',
      '',
      'Inline `code_with_a_very_long_identifier_that_does_not_break_anywhere_at_all_xxxxxxxx` here.',
      '',
      `![A wide test image](https://${IMAGE_HOST}/wide.png)`,
      '',
      '> A quote with a [link](https://example.org) inside.',
    ].join('\n'),
  },
  {
    title: 'Очень длинный заголовок поста, чтобы проверить перенос строк на телефоне',
    lang: 'ru',
    tag: 'тест длинныйтегбезпробеловдляпроверкипереноса',
    content: 'Текст поста на русском языке.\n\n## Подзаголовок\n\n- пункт один\n- пункт два',
  },
];

async function findSlug(page, title) {
  const res = await page.request.get(`${BASE}/search?q=${encodeURIComponent(title)}`);
  const m = (await res.text()).match(/href="[^"]*\/post\/([\w%.~-]+)"/);
  return m ? decodeURIComponent(m[1]) : null;
}

async function seed(browser) {
  const ctx = await newContext(browser, [1280, 800]);
  const page = await ctx.newPage();
  await login(page, 'writer');
  const slugs = [];
  for (const post of SEED_POSTS) {
    let slug = await findSlug(page, post.title);
    if (!slug) {
      await page.goto(`${BASE}/controller?action=writePost`);
      await page.selectOption('select[name=type]', 'publish');
      // phase 8 part 4: the post's language (S9); the editor starts at the interface's, English here
      await page.selectOption('select[name=postLanguage]', post.lang);
      await page.fill('input[name=title]', post.title);
      await page.fill('textarea[name=content]', post.content);
      await page.fill('input[name=tag]', post.tag);
      await submit(page, 'form.post-write [type=submit]');
      // a saved post is shown at its readable address, /post/<slug>
      const shown = new URL(page.url()).pathname.match(/\/post\/([^/]+)$/);
      slug = shown ? decodeURIComponent(shown[1]) : null;
      if (!slug) throw new Error(`seed: "${post.title}" was not saved (${page.url()})`);
      if (slugs.length === 0) {
        await page.fill('#comment-content',
          'A comment with a long word: Supercalifragilisticexpialidociousxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx\n\nand a second paragraph.');
        await submit(page, 'form.stacked-form [type=submit]');
      }
    }
    slugs.push(slug);
  }
  await ctx.close();
  await seedMember(browser, slugs[0]);
  return slugs;
}

// Signs `member` up if the log-in fails, leaves the held comment under the post unless it is there
// (as waiting, or approved by hand meanwhile), and a request to become a writer unless one waits
async function seedMember(browser, slug) {
  const ctx = await newContext(browser, [1280, 800]);
  const page = await ctx.newPage();
  const [email, password, login] = ACCOUNTS.member;
  await page.goto(`${BASE}/controller?action=login`);
  await page.fill('#email', email);
  await page.fill('#passwd', password);
  await submit(page, 'form [type=submit]');
  if (await page.$('#passwd')) {
    await page.goto(`${BASE}/controller?action=signUp`);
    await page.fill('#email', email);
    await page.fill('#login', login);
    await page.fill('#passwd', password);
    await page.fill('#passwordRepeat', password);
    await submit(page, 'form [type=submit]');
  }
  await page.goto(`${BASE}/post/${encodeURIComponent(slug)}`);
  if (!(await page.content()).includes(HELD_COMMENT)) {
    await page.fill('#comment-content', HELD_COMMENT);
    await submit(page, 'form.stacked-form [type=submit]');
  }
  // phase 8 part 4 (S14): the member likes and saves the first seed post, unless done on a run before
  for (const label of ['Like post: ', 'Save for later: ']) {
    const button = page.locator(`button[aria-label^="${label}"]`);
    if ((await button.getAttribute('aria-pressed')) !== 'true') await submit(page, `button[aria-label^="${label}"]`);
  }
  await page.goto(`${BASE}/controller?action=writerRequest`);
  if (await page.$('#note')) {
    await page.fill('#note', 'I would like to write about accessibility testing in three browser engines.');
    await submit(page, 'form.stacked-form [type=submit]');
  }
  await ctx.close();
}

module.exports = {
  BASE, OUT, ACCOUNTS, external, mkdir, newContext, submit, login, axe, overflow, ariaSnapshot, seed,
  SEED_POSTS, HELD_COMMENT,
};
