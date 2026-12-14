# Functionality review: Blog (`by.bsuir:blog`)

*Originally written against `main` (aec5da2) on 2026-11-16 by a Claude Code review agent, by reading the code (actions, services, repositories, JSPs, CSS, message bundles and `create.sql`), and reconciled with `develop` (28e5c76) the same day. This review did not run the app; later that day the phase 0 work ran it (Tomcat 9.0.123 via Cargo, JDK 25.0.4.1, MySQL 8.4.13, Connector/J 8.0.16), and statements it confirmed are marked **Observed (2026-11-16)**. It was then updated on 2026-11-17 for phases 1 and 2 of `doc/plan.md` (commits e28a6a4..52b1bc8 and 503a917..2b11202, made on 2026-11-16). It now describes the code after phase 2: every status those phases changed names the commit that changed it, and the develop notes are kept where they explain how a feature got where it is. Notes marked **Phase 3**, **Phase 4 part 1**, **Phase 4 part 2** (b747c29..faf79d1, 2026-11-25) and **Phase 5 part 1** (8424e22..71bc8e5, 2026-11-25) record the later phases.*

This document looks at the application as a product: what visitors and members can do today, what the UI is like, and what features are missing or worth adding. It complements `doc/arch.md` (how the code is built) and `doc/review.md` (technical defects and a technical roadmap). Technical findings are not repeated here. They are referenced by their ids in `doc/review.md`, for example "review A2".

**Path conventions.**
- Java files are relative to `src/main/java/by/bsuir/blog/`.
- `pages/`, `fragment/` and `tags/` mean `src/main/webapp/WEB-INF/pages/`, `.../fragment/` and `.../tags/template/`.
- `css/` means `src/main/webapp/css/`, and `web.xml` means `src/main/webapp/WEB-INF/web.xml`.
- `messages_en` and `messages_ru` mean `src/main/resources/Blog-messages_en.properties` and `..._ru.properties`. `create.sql` is in `src/main/sql/` (it moved there from `src/main/resources/` in 30f3756, so it is no longer packaged into the WAR).
- **Since phase B part 4 of `doc/cloud-plan.md`** `create.sql` only drops and recreates the empty database and creates the development accounts; the DDL is in the migration scripts `src/main/resources/db/migrations/V001__schema.sql` and `V002__grants.sql`, and the seed data in `src/main/sql/seed-dev.sql`. Citations of `create.sql` lines here refer to the file before that change.

**How to read the statements.**
- A plain statement with a `path:line` citation was checked in the code.
- **Inferred:** behaviour or appearance deduced from the code plus standard browser, servlet or Java behaviour, and not observed.
- **Observed (2026-11-16):** seen in the phase 0 run.
- **Observed after phase 1/2 (2026-11-16):** seen in a run that phase 1 or phase 2 recorded in its commit messages or in `doc/review.md` (Tomcat 9.0.123 via Cargo; MySQL 8.4.13 by hand and in Docker Compose; Connector/J 8.0.16 in phase 1 and 26.10.0 in phase 2).
- **Judgement:** product opinion.
- **On develop:** says what develop changed compared with main, where that matters.
- **Phase 1** / **Phase 2** / **Phase 3** / **Phase 4 part 1** / **Phase 4 part 2** / **Phase 5 part 1:** says what those phases changed, with the commit.
- **Phase 5 part 3:** the phone layout, accessibility and the self-hosted font (2026-11-25, 211df43..73269a3).
- **Observed (phase 5 part 3, 2026-11-25):** seen in a headless Chromium (Playwright 1.65.1) with axe-core 4.14.1, recorded under phase 5 part 3 in `doc/plan.md`: 100 page views (12 pages, three kinds of visitor, two languages, 360×740 and 1280×800) screenshotted and checked.
- **Observed (phase 5 part 1, 2026-11-25):** seen in the scripted run recorded under phase 5 in `doc/plan.md` (87 checks in English and Russian).
- **Observed (phase 4, 2026-11-25):** seen in the runs recorded under phase 4's "Done when" in `doc/plan.md` (part 2: a scripted walk through every page in English and Russian).
- **Tested on MySQL (phase 3):** shown by an integration test (`./mvnw clean verify -Pit`) on MySQL 8.4.13; **Observed after phase 3 (2026-11-25):** seen in the run of the application that phase 3 recorded in `doc/plan.md`.

**Status words used in the capability tables.**

| Status | Meaning |
|---|---|
| Working | Reachable from the UI and does what it says, given valid data in the database |
| Partly working | Reachable and useful, but with a significant gap |
| In UI, broken | A link, page or form exists, but the result is wrong, empty or an error |
| Backend only | Service or repository code exists, but no action or page calls it. "(defective)" means that code would fail when called |
| Schema only | Tables or columns exist, but no code uses them for this purpose |
| Absent | No trace in the code or the schema |

## 1. Summary

**After phase 8 part 4 (2026-12-07): phase 8 is done.** Every post has a language, English or Russian, chosen in the editor (which starts at the interface language); a post in the other language than the page's has its title and text marked with `lang`, so screen readers switch voice and browsers hyphenate it rightly, and its `og:locale` follows it (S9). The feed, categories, tags, archive months, an author's posts, the search results and the saved list offer "All · English · Русский" above the cards, a `?lang=` query parameter kept by the pages and the old addresses' redirects, needing no session; the RSS feed takes it too (`/feed.xml?lang=ru`). The sidebar and the tag index keep counting the whole blog. Members like posts and save them for later (S14): each is a toggle button under a published post (`aria-pressed`, named after the post), one like and one bookmark per member and post; every card and the post show the number of likes, read for a whole list page in one more query; "Saved" in the navbar is the member's private list, newest saved first, of the posts they may still see. A post's likes and bookmarks are deleted with it, a member's with their account. Anonymous readers see the counts, no buttons, and still get no cookie.

**After phase 8 part 3 (2026-12-07).** Comments, like posts, are under CC BY 4.0 (the footer, the about texts, RSS and a note under both comment forms). A post's share section has a "Copy link" button, shown by a second optional script (`js/copy-link.js`) and announcing the copy in a live region; without JavaScript the address stays to select. New members' comments wait for an admin's approval until one of them is approved (S10): a waiting comment is shown only to its author (marked "Waiting for approval") and to admins, is counted nowhere public, and admins approve or delete it from a queue in the admin area; writers' and admins' comments are never held. Members ask to become writers with a short note (S15), see the request's state on their "Become a writer" page, and admins approve (the member is a writer from their next page) or decline it with an optional reason. Anonymous reading pages still set no cookie, and every page keeps its number of statements.

**After phase 8 part 2 (2026-12-07).** The reading pages have readable addresses: `/blog/post/<slug>`, `/blog/category/<slug>`, `/blog/tag/<title>`, `/blog/author/<login>` (and `/posts`, `/comments`), `/blog/archive/<yyyy>/<mm>`, `/blog/tags`, `/blog/about`, `/blog/search?q=…`, the feed at `/blog/` (`?page=n` on every list) and the RSS feed at `/blog/feed.xml`. Every link, canonical address, share link, RSS link and redirect uses them; the old `/blog/controller?action=…` addresses of these pages answer with a permanent redirect (301), so existing links keep working. `/blog/sitemap.xml` lists the visible pages for search engines and `/blog/robots.txt` names it (S13). Forms, the editor, the settings and the admin area keep their `/blog/controller` addresses.

**After phase 8 part 1 (2026-12-07).** The owner asked for the features phase 7 had left out, done in phase 8 in parts (`doc/plan.md`). Part 1 added the small ones: every page describes itself to search engines and link previews (a description, a canonical address and Open Graph tags, S12), a post offers plain share links to Telegram, X, VK and email and shows its address to copy (S12), cards and posts show the reading time (the rest of S5), author pages show an avatar made from the login, a bio, the registration date and the numbers of posts and comments the viewer may see (S7), members edit their own comments, and the sidebar's archive groups its months by year. The owner also chose licences: posts are under CC BY 4.0 (footer, about page, RSS, editor) and the source code under MIT (`LICENSE`). Anonymous reading pages still set no cookie, and list pages still cost four statements.

**After phase 7 (2026-11-30).** Besides the clean-up of parts 1 and 2, the owner chose the "reading extras" for part 3: every post card shows its number of comments (in correct Russian plural forms), a post lists up to five related posts, the reading pages have a sidebar with the categories, the most used tags and the months with posts and their counts, each month has an archive page, admins pin posts to the top of the feed, and an about page in both languages is linked from the footer. Everything counts only what the public may see, and anonymous reading pages still set no cookie. Sharing and SEO (S12, S13), community features (S7, S9, S10, S14, S15), image upload (S16) and notifications (S17) were not chosen and are not planned.

**After phase 5 (2026-11-25).** Besides the minimum complete blog of phase 4, readers page through, search and subscribe (RSS) to posts written in Markdown and published now or later; members manage their profile, email, login and password; admins manage users, categories and tags. Part 3 made every page work on a 360-px phone (a "Menu" disclosure, a fluid column, nothing wider than the screen) and meet the basics of accessibility (one `<h1>`, landmarks, a skip link, a keyboard- and touch-friendly language menu, 4.5:1 contrast, underlined links, labelled fields with announced errors), with axe-core reporting no violation on the pages checked; the font is served by the application, so no page calls a third party. What follows is the state after phase 4, then after phase 3, kept for the record.

**After phase 4 (2026-11-25).** The app is a minimum complete blog in English and Russian: visitors read, members comment, writers draft, publish, edit and delete their posts, and admins delete any post or comment; access is checked centrally, posts keep their paragraphs, dates are localised, drafts are private and no UI text is left untranslated. What follows is the state after phase 3, kept for the history; the rows of section 2 and the notes of section 3 carry the phase 4 changes.

**State after phase 3.** The app is a multi-author reading site with a working account system and a basic write side.
- **Reading works.** A visitor can list published posts newest first, filter them by category or tag, read a post with its comments, and open an author's page with that author's posts and comments. Since 20fdb02 every list is newest first, not only the feed.
- **Accounts work (phase 1).** The sign-up form registers a new account and logs it in (033e0f1, cf9aa7d, f291ff4, b3d0db3), log-in works for new and seeded accounts (cf9aa7d, 4868ab0, e28a6a4), and log-out exists (develop).
- **Writing works, with rough edges.**
  - Develop added a post editor that really saves posts (as drafts or published) and a comment form. Since e28a6a4 a user can comment more than once.
  - A slug must still be typed by hand and be unique (review F6), errors are not shown on the forms (review B11), and any logged-in user can publish (review A4).
  - Nothing on screen can edit a profile, edit or delete content, or use the admin and writer roles.
- **A fresh install has content.** Since e28a6a4 the seed script loads completely: four posts, three comments, 22 tags (21 since phase 3 removed a duplicate, 61abac1) and six accounts with documented development passwords (2.0).
- **Errors are honest (phase 1).** An unknown page, post, user, category or tag answers 404 with a "Page not found" page (04bddb2, 845b994), any failure answers a friendly 500 page without a stack trace (fb0266c), and an empty list says "No posts here yet." (845b994).
- **Phase 2 is mostly invisible to users.** The app now deploys while the database is down, shows the 500 page until the database answers, and recovers after a database restart without a redeploy (review C1, C2, C5; observed after phase 2).
- **Phase 3 made the write side correct, mostly below the screens.** Saving a post with its tags is atomic and no longer drops failing tags; a taken title or slug brings the editor back instead of a 500 page; a comment to a post that does not exist is a 404 (observed after phase 3). Since 61abac1 category slugs and tag titles are unique, and the seed has 21 tags.

The service layer is still further along than the UI. Since phase 3 every backend method in 2.4 works when called and is tested against MySQL (editing and deleting posts and comments, profile changes, password change, deleting tags and users), but no screen calls them yet (plan phase 4 and 5).

**UI.**
- **Judgement:** the templated pages share one simple, coherent reading layout: dark header, sticky navbar, a single column of white cards, and a footer.
- The weak points are these:
  - feedback: the editor and comment form show no error at all and land on the home page (review B11). (Phase 1 fixed the other half: "Some error happened" no longer covers errors and empty results alike, 845b994.)
  - labels: fixed in 6197baa. The 13 missing message keys exist, so no label shows `???blog.…???` any more (review B9);
  - dead ends: the log-in and sign-up pages have no way back. (Phase 1 hid the crashing "Profile settings" link, 60910d8, and unknown users now get the 404 page, 845b994.);
  - text that is hardcoded or not translated, less of it since 845b994 and 6197baa (3.8);
  - no mobile layout at all;
  - several basic accessibility problems.

**Top missing features:**
- sign-up and log-in that work (done in phase 1; U1, U2);
- writing posts without typing a slug, with feedback on errors;
- comments beyond one per user (done in e28a6a4), and deleting your own;
- editing and deleting your own content;
- pagination;
- publishing a draft later;
- an admin role that can actually moderate;
- error and empty states that tell the truth (done in phase 1; N1).

Section 6 gives the order.

## 2. Current functionality by visitor type

### 2.0 What a fresh install contains

- `create.sql` creates the application's database account `blog` (`create.sql:38-39`, 561d1c0), the three roles (`:123-125`), six accounts with a `user_info` row each (`:128-153`), three categories (`:156-158`), four published posts (`:162-183`), three comments (`:188-193`), 21 tags and 8 post-tag links (22 tags until phase 3 removed the duplicate "C", 61abac1).
  - **Phase 1:** fixed in e28a6a4 (review F1). Before, the script stopped at the first post insert, so there were no posts, comments or tag links.
- **The six accounts** log in with the development password `<login>-dev`, listed at the top of the script (`create.sql:9-17`):
  - `admin`, role admin;
  - `writer`, `alexey`, `fushiguro` and `designer`, role writer, the authors of the four posts;
  - `Andrey2008`, role user, the author of two seed comments.
  - Before e28a6a4 the admin was the only account, and it could not log in: its password was plain text and it had no `user_info` row (review A2, D2).
- New accounts can be created through the sign-up form (review B8, fixed in 033e0f1).
- **Observed after phase 1/2 (2026-11-16):** the script loads on MySQL 8.4.13 with no errors or warnings, by hand and through Docker Compose, and leaves 6 users, 6 `user_info` rows, 3 roles, 3 categories, 4 posts, 3 comments, 22 tags and 8 `post_tag` rows; all six seeded accounts log in.
- **Observed (2026-11-16), before phase 1:** after `create.sql` (run with `--force`), the database held 3 roles, the admin, 3 categories, 22 tags, and no posts, comments or post-tag links; the home page was HTTP 200 with "Some error happened. No posts...", and on develop no action through the UI could write anything.

The tables below describe the code after phase 2. Since e28a6a4 a fresh install has data for every reading row.

### 2.1 Anonymous visitor

| Capability | Status | Evidence | Notes |
|---|---|---|---|
| List all posts (home page) | Working | `DefaultAction.java:37-47`, `PostServiceImpl.java:80-95`, `PostRepositoryImpl.java:122-135`, `pages/main.jsp` | **On develop:** published posts only, newest first. Reached through the header logo (`fragment/header.jspf:3`), `/blog` or "Feed". No pagination. **Phase 5 part 1:** ten posts a page with "Newer posts"/"Older posts" links and "Page n of m", in three queries per page (8424e22); a page past the last or a malformed page number is 404; scheduled posts are left out until their date (546e94b); card excerpts are plain text taken from the Markdown (7b76ba7). **Observed (phase 5 part 1).** |
| "Feed" link in the navbar | Working | `fragment/navbar.jspf:4-6` links to `latestPost`, registered at `ActionFactoryImpl.java:37` | **On develop:** fixed; it shows the same list as the home page (observed: HTTP 200). |
| Browse a category | Working | `navbar.jspf:7-24` (three fixed slugs), `fragment/post.jspf:39-44`, `RelatedPostAction.java:58-61`, `PostRepositoryImpl.java:99-109` | Published posts only. **Phase 1:** newest first (`:104`, 20fdb02); an empty category says "No posts here yet.", and an unknown one answers 404 (845b994, review B6). **Phase 5 part 1:** paginated like the feed; the page links keep the category (8424e22). |
| Browse a tag | Working, but only from the tag links on a post | `fragment/tag.jspf:7-16`, `RelatedPostAction.java:54-57`, `PostRepositoryImpl.java:87-97` | No page lists the tags. Published only. **Phase 1:** newest first (`:92`, 20fdb02); an unknown tag answers 404 (845b994). **Phase 5 part 1:** paginated like the feed (8424e22). |
| Read a post | Working | `PostDetailAction.java:38-57`, `pages/postDetail.jsp` | **Phase 8 part 1:** the head describes the post as an article (its excerpt, its one canonical address, its dates and category, 7e9979b), it shows the reading time (8a38ddd), and a published post offers share links to Telegram, X, VK and email with its address shown to copy (636b587). **Phase 1:** an unknown or empty slug answers 404 with "Page not found" (845b994); on develop it was HTTP 200 with the no-posts text. A draft can be read by anyone who knows its slug (review F4). See 3.9 for how the text is shown. **Phase 4 part 2:** the body keeps its paragraphs and line breaks, the date is localised (3.9); a draft is 404 for everyone but its author and admins (4a545ec). **Phase 5 part 1:** the body is Markdown, rendered with raw HTML escaped and only http, https, mailto and relative links (7b76ba7); a scheduled post is 404 like a draft until its date, and its author and admins see it marked "Scheduled" with the date (546e94b). **Observed (phase 5 part 1).** **Phase 8 part 3 (bb0dc0a):** a "Copy link" button beside the address (shown by `js/copy-link.js`, a live region says "Link copied."); without JavaScript the address stays to select. |
| Read comments | Working (read only for visitors) | `postDetail.jsp:68-101`, `PostServiceImpl.java:167-168` | Anonymous visitors see "Log in to write a comment." above the comments (`postDetail.jsp:50-52`; the key was added in 6197baa, review B9). It is not a link. **Phase 4 part 1:** "Log in to write a comment." is a link to the log-in page (da2a687). **Phase 4 part 2:** after logging in through it the reader is back on the post (f4c1613); comments keep their line breaks and carry an anchor `#comment-<id>`. **Phase 8 part 3 (b04c766):** a comment waiting for an admin's approval is shown only to its author, marked "Waiting for approval", and to admins; no card, author page or Comments tab counts or lists it for anyone else. |
| View an author's profile | Working | `UserProfileAction`, `pages/userProfile.jsp`, `fragment/userDetail.jspf`, `fragment/userAbout.jspf`, `view.Avatar` | **Phase 8 part 1 (b40b858, 9ed2a2a, S7):** an avatar of initials on a colour chosen by the login (nothing fetched from another server), the bio, the registration date and the numbers of posts and comments the viewer may see (drafts and scheduled posts only for their author), in one more statement. **Observed:** writer's page counted 2 posts for anonymous readers, Andrey2008 and admins, and 4 for writer with a draft and a scheduled post. Before: The card shows name and surname, `@login` and three tabs, and nothing else. The seeded accounts have names (e28a6a4), but nothing lets a user set one (see U7), so for users who signed up the name line is blank. **Phase 1:** an unknown login answers 404 (845b994); the admin and `Andrey2008` now have `user_info` rows (e28a6a4). **Phase 2:** a user without a `user_info` row gets a card without name details instead of an error (5d2ee8b). **Observed after phase 2:** on Connector/J 26.10.0 a user with no `user_info` row has working profile, posts and comments pages, and the admin's profile renders (review D2). |
| View an author's posts | Working | `UserPostAction.java:46-75`, `pages/userPost.jsp` | **On develop:** visitors see only published posts (`PostRepositoryImpl.java:64-74`). **Phase 1:** newest first (`:69`, 20fdb02). **Phase 5 part 1:** paginated; the author's own list also holds their scheduled posts, marked (8424e22, 546e94b). |
| View an author's comments | Working | `UserCommentAction`, `pages/userComment.jsp` | **On develop:** the post links work (review B3 fixed; observed). **Phase 1:** a user with no comments gets "No comments yet." (`userComment.jsp:4-6`, 845b994). A post is still listed once per comment (review F2), which became reachable when e28a6a4 allowed several comments per user (3.4). **Phase 4 part 2 (13434f5):** each post once (the query had been fixed with `IN` before), with its author and the user's comments, each dated and linked to the comment on the post; drafts only for viewers who may open them; its own empty state, "This user has not commented on anything yet." **Observed (phase 4).** |
| Switch language (EN/RU) | Working | `fragment/language.jspf:1-14`, `filter/LocaleFilter.java` | Hover-only menu (3.7); **phase 5 part 3:** a `<details>` that opens with the keyboard and on touch screens. **On develop:** the commented-out menu was removed from the log-in and sign-up pages, so it is entirely absent there. **Phase 4 part 2:** on every page, the log-in and sign-up pages included; every string is translated and `<html lang>` follows the choice (6297156); only `en` and `ru` are accepted; a first `?language=` no longer loops, a switch after a failed form no longer replays it, and log-out keeps the language (37f518c, c2cbb85). |
| Register ("Sign up") | Working | `pages/signUp.jsp:25-40`, `SignUpAction.java:39-74`, `UserServiceImpl.java:86-107` | **Phase 1:** the action reads the form's `login` field (033e0f1, review B8); the stored password is a real bcrypt hash (cf9aa7d, review A2); a taken email, a taken login and invalid input each get their own message in English or Russian (f291ff4); email and login are checked against the schema's 50-character limits (b3d0db3); the session id changes on success (f291ff4). The action, page and label were renamed from "Sign in" to "Sign up" (7cd9bab). A failed sign-up does not log anyone in (review A1, fixed on develop). The action still accepts GET (review A5). **Observed after phase 1/2:** a Cyrillic login signed up through the form is stored as UTF-8 and can log in. **Phase 4 part 1:** only a POST with the CSRF token creates an account; a GET shows the form (26bfc0b, fa91da7; review A3, A5). |
| Log in | Working | `pages/login.jsp`, `LoginAction.java:39-76` | **Phase 1:** an unknown email, a wrong password and an empty field all show "Wrong email or password." in the UI language (4868ab0); a malformed stored hash is a failed log-in, not HTTP 500 (cf9aa7d); the session id changes on success (4868ab0); a user who is already logged in is sent to the home page. **Observed after phase 1/2:** all six seeded accounts log in. **Before phase 1** (observed 2026-11-16): log-in failed for every account (review A2, B10). **Phase 4 part 1:** POST only, with the CSRF token; the session id and the token change; after being sent here from a protected page, the user returns to it (26bfc0b, fa91da7). **Phase 4 part 2:** also from a post's "Log in to write a comment" link, and after signing up from there; only addresses of the application's controller are followed (f4c1613). The page has the language menu and a link home (6297156, 6db683f). |
| Search | Working | `SearchAction`, `pages/search.jsp`, the box in `fragment/navbar.jspf` | **Phase 5 part 1 (4022361):** title and text with `LIKE`, ignoring case (Cyrillic too); `%`, `_` and `\` match as typed; only posts the reader may see (published, plus their own drafts and scheduled posts); paginated; an empty search shows a hint. **Observed (phase 5 part 1).** |
| RSS feed | Working | `RssAction`, `view/RssFeed.java`; `<link rel="alternate">` in every `<head>` and a link in the footer | **Phase 5 part 1 (c08eea2):** RSS 2.0 of the ten newest published posts with absolute links built from the request, RFC 822 dates in UTC and plain-text excerpts. **Observed (phase 5 part 1):** well-formed, with a Cyrillic title and an `&` in a title. |
| Pagination | Working | `dto/Page.java`, `fragment/pagination.jspf` | **Phase 5 part 1 (8424e22):** every post list (feed, category, tag, a user's posts, search). **Phase 8 part 4:** the page links keep the language filter (`?lang=ru&page=2`). |
| Posts in the reader's language | Working | `fragment/languageFilter.jspf`, `view.PostLanguage`, `PostFilter.withLanguage`, `RssAction` | **Phase 8 part 4 (e1e20ae, 0c99dad, S9):** each post has a language (`p_lang`, en or ru); its title and text carry `lang` where it is not the page's, and its `og:locale` follows it. The feed, category, tag, archive month, an author's posts and search offer "All · English · Русский" (`?lang=en` / `?lang=ru`, no session, kept by pagination and the 301 of old addresses; any other value lists everything); `/feed.xml?lang=ru` is the feed of the Russian posts in a Russian channel. The sidebar's counts do not follow the filter. **Observed.** |
| Likes on posts and cards | Working (count only) | `fragment/post.jspf`, `postDetail.jsp`, `ReactionRepository` | **Phase 8 part 4 (a6ac706, S14):** "3 likes" / "3 отметки «Нравится»" on every card (one more `IN` query per list page) and on the post; an anonymous reader sees no button and gets no cookie. **Observed.** |
| Comment counts and reading time on post cards | Working | `fragment/post.jspf`, `PostCommentRepository.countByPostIds`, `view.Plural`, `service.util.ReadingTime` | **Phase 7 part 3 (2d74181, S5):** "3 comments" / "3 комментария" on every card of every list, read for the whole page in one `IN` query (a list page costs four statements). **Phase 8 part 1 (8a38ddd):** "5 min read" / "5 минут чтения" from the word count stored with the post (`p_wordCount`, 200 words a minute, at least one minute); no statement added. **Observed** in both languages (0, 1, 3 and 22 comments). **Phase 8 part 3 (b04c766):** only approved comments are counted, in the same query; a comment waiting for approval adds nothing to the card. **Observed** with curl. |
| Related posts | Working | `PostService.getRelated`, `PostFilter.relatedTo`, `postDetail.jsp` | **Phase 7 part 3 (28568b0, S3):** up to five visible posts in the post's category or sharing a tag, newest first, in one query; drafts and scheduled posts are not listed. **Observed.** |
| Sidebar | Working | `view.SidebarContent`, `fragment/sidebar.jspf`, `PostService.getSidebar` | **Phase 8 part 1 (550e85c):** the archive's months are grouped by year, a `<details>` per year with its count, the newest year and the shown month's year open. **Phase 7 part 3 (f2a6d7a, S4):** on the feed, category, tag, archive, post, tag index and about pages: the categories (in the page's language), the ten most used tags (and "All tags") and the months with posts, each with its number of visible posts; beside the content from 48em, after it on a phone; three queries per page, not cached. **Observed** in both languages and in the browser checks. |
| Archive by month | Working | `ArchiveAction`, `view.MonthName`, the sidebar's month links | **Phase 7 part 3 (fe7847d, S6):** `action=archive&year=…&month=…`, paginated, headed "Archive: December 2021" / "Архив: Декабрь 2021"; a malformed or out-of-range month, a month with only hidden posts and a page past the last are 404. **Observed.** |
| About page | Working | `AboutAction`, `pages/about.jsp`, `src/main/resources/about/` | **Phase 7 part 3 (c907ada, S18):** what the blog is, who writes, how to take part, how to find posts, privacy and contact (the administrator's profile), in English and Russian, linked from the footer. No licence statement: the owner had not chosen one. **Phase 8 part 1 (c775f8e):** a section on the licences (posts CC BY 4.0, code MIT), and the footer of every page names the posts' licence. **Observed.** **Phase 8 part 3 (c85c41f):** the licence section, the footer and the RSS `<copyright>` name comments too (owner, 2026-12-07). **Observed** with curl in English and Russian. |
| Readable addresses | Working | `controller.Router`, `routing.Routes`, `web.xml` | **Phase 8 part 2 (S13):** `/blog/post/<slug>`, `/blog/category/<slug>`, `/blog/tag/<title>` (encoded, a title's `/` kept), `/blog/author/<login>` (with `/posts` and `/comments`), `/blog/archive/<yyyy>/<mm>`, `/blog/tags`, `/blog/about`, `/blog/search?q=`, `/blog/` and `/blog/feed.xml`, with `?page=n` on lists; the old `controller?action=…` addresses answer 301; an unknown path is 404. **Observed** under `/blog` and `/journal`. |
| Sitemap and robots.txt | Working | `SitemapAction`, `view.SitemapXml`, `RobotsAction` | **Phase 8 part 2 (S13):** `/blog/sitemap.xml` lists the home page, tag index, about page, the categories, tags and months with visible posts and every visible post with `lastmod`, never a draft or scheduled post, in four queries; `/blog/robots.txt` disallows `/controller` and `/search` and names the sitemap. Effective for crawlers only at the host's root. |

### 2.2 Logged-in user

Since phase 1 a session comes from the log-in or sign-up form (2.1). On develop the only way to one was a hand-made sign-up request that sent the `userLogin` parameter (review B8, A3).

| Capability | Status | Evidence | Notes |
|---|---|---|---|
| See that you are logged in | Working | `navbar.jspf:25-52` | The navbar shows your login, "Log out" and "Write Post" instead of "Log in" / "Sign up". **Phase 1:** the login is escaped (fc0ee72, review A3), the log-out label exists (6197baa, review B9), and "Profile settings" is hidden (60910d8). **Phase 4 part 1:** the session holds a `SessionUser` (id, login, role; 4d448c5); "Write Post" is shown only to writers and admins (28c2c5e). |
| My page | Working | `UserHomeAction`, `pages/userHome.jsp` | **Phase 8 part 1:** the Profile tab of one's own page, with the bio and counts that include one's drafts and scheduled posts. Before: The same card as the public profile, with nothing personal on it: no settings, no drafts list, no email. **Phase 1:** without a session it redirects to the log-in page (`UserHomeAction.java:41-44`, 845b994). **Phase 5 part 2:** the profile card shows the registration date; settings have their own page. |
| Write a post | Working (writers and admins) | `pages/postWrite.jsp`, `SendPostAction.java`, `PostServiceImpl.save` | **Phase 3:** the post, its new tags and its links are saved in one transaction, failing tags are reported instead of dropped (f65a3e9, 49d1b2f), and a taken title or slug, an empty title or slug, or a tag over 100 characters brings the form back with nothing stored instead of a 500 page (61abac1; observed after phase 3). The rest of this row describes the state before. **On develop:** saves the post with title, body, category (three fixed slugs), space-separated tags and a draft/publish choice, then redirects to the home page (observed: a published post with two new tags was saved and linked). Gaps: the slug must be typed by hand and be unique, and a taken title or slug ends on the 500 page (review F6; since fb0266c the friendly page, not a stack trace); errors are never shown (review B11); since 6197baa the labels are translated, but the body still starts as "Text..." (`postWrite.jsp:54`); any logged-in user can publish (review A4); the post and its tags are not saved atomically, and failing tags are dropped silently (review C4). **Phase 4 part 1:** only writers and admins reach the editor and `sendPost` (26bfc0b); categories come from the database; the slug is generated from the title with Cyrillic transliteration and numbered when taken; a taken title and other invalid input are shown on the form, which keeps what was typed; a published post is shown afterwards, a draft lands on the author's list (430d9cd, 23eb6fa, d674fb4). **Observed (2026-11-25).** **Phase 5 part 1:** the body is Markdown, with a short syntax hint under it (7b76ba7); a publication date and time in UTC, said next to the field, schedules the post (546e94b). |
| Edit or delete your own post | Working | `PostServiceImpl.update`, `delete` | **Phase 3:** `update` changes the post in place, its tags included, and sets `updatedAt` (e02aec7); `delete` removes its comments and tag links first, in one transaction (343fcfa). Tested on MySQL. No screen yet (plan phase 4). **Phase 4 part 1:** the author sees "Edit" and "Delete" on their post; edit reuses the editor and keeps the slug; delete asks for confirmation on its own page and removes the comments and tag links too. Another member's post is 403, also by a crafted request; an unknown post is 404 (7008e81, b8e89fb). **Observed (2026-11-25).** |
| Comment on a post | Working | `postDetail.jsp:47-66`, `SendCommentAction.java:36-62`, `PostCommentServiceImpl.java:99-123` | **On develop:** the form under the post saves the comment and redirects to the home page, not back to the post (review B11). **Phase 1:** a user can comment more than once, because `pc_u_login` is no longer `UNIQUE` (`create.sql:96,99`, e28a6a4, review F2); the button says "Send" (6197baa). The text box still starts with "..." (`postDetail.jsp:59`), and an anonymous POST to `sendComment` ends on the 500 page (review A4). **Phase 3:** a comment to a slug no post has is answered with the 404 page (30a1ede; observed after phase 3). **Phase 4 part 1:** logged-in users only (an anonymous POST is sent to log in); after sending, back to the post; an empty comment is shown on the post page with the typed text; a placeholder replaces "..." (da2a687). **Phase 8 part 3:** a note under the box says the comment is under CC BY 4.0 (c85c41f); a member's comments wait for an admin's approval until one is approved, and a notice says so (b04c766). |
| Ask to become a writer | Working (members with the role user) | `WriterRequestAction`, `SendWriterRequestAction`, `pages/writerRequest.jsp`, `WriterRequestService` | **Phase 8 part 3 (c23a764, fcdf403, S15):** from the settings or one's own author page; a note of up to 500 characters, one waiting request at a time; the page shows the state (waiting, approved, declined with the admin's reason) and lets a declined member ask again. **Observed** with curl in English and Russian. |
| Like a post | Working | `LikePostAction`, `ReactionService`, `postDetail.jsp` | **Phase 8 part 4 (a6ac706, S14):** a toggle button "Like" under a published post (`aria-pressed`, "Like post: <title>"), a POST with the CSRF token that comes back to the post; one like per member and post (a second does nothing); a draft or scheduled post is 404, also for its author. **Observed.** |
| Save posts for later | Working | `SavePostAction`, `SavedPostsAction`, `pages/saved.jsp` | **Phase 8 part 4 (be6ec26, S14):** "Save for later" beside Like; "Saved" in the navbar lists one's own saved posts, newest saved first, paginated and filterable by language, only those one may still see (a post taken back to a draft leaves it until it is published again); nobody else sees the list (it always shows the session's member; anonymous readers are sent to log in), and it is sent `no-store`. **Observed.** |
| Edit or delete your own comment | Working | `PostCommentServiceImpl.update`, `delete`, `EditCommentAction`, `UpdateCommentAction`, `pages/commentEdit.jsp` | **Phase 8 part 1 (907f918):** an Edit link under one's own comments (named like Delete) opens a form; only the author may save it (403 for anyone else, admins included; 404 for a comment on a post the user may not see), and an edited comment shows "edited" with the date (`pc_updatedAt`). **Observed:** writer's GET and POST on another's comment 403, a forged token 403, a blank text refused with its message, the edit redirected to the comment's anchor. Before: **Phase 3:** `update` changes the text only and keeps post, author and date (ec4b0ba, review D1); `delete` works. No screen yet. **Phase 4 part 1:** a "Delete" button under your own comments (any comment for an admin); another member's comment is 403 even by a forged request (aa863d1). Editing comments has no screen yet. **Phase 8 part 3 (b04c766):** one's own waiting comment can be edited and deleted like an approved one, and stays waiting when edited; an approved one stays approved; someone else's waiting comment is 404 to edit or delete. |
| Profile settings (name, surname, bio, email, login, password) | Working | `navbar.jspf:38-46` hides the link in a JSP comment; `UserServiceImpl.java:198-209,240-248` | **Phase 1:** the link to the unregistered `changeSettings` crashed with HTTP 500 on develop; 60910d8 hid it until U7 exists. **Phase 3:** `update` (email, login, name, surname; a taken email or login is reported) and `changePassword` work and are tested on MySQL (ef513b4). **Phase 5 part 2: done** (3d2fbe5): `action=settings` (navbar "Profile settings") with three forms: name and surname; email and login with the current password (comments follow the new login); password (current, new twice). Other sessions end after a password change. |
| Log out | Working | `LogoutAction.java`, `navbar.jspf:32-37` | **On develop:** new. It invalidates the session and redirects home (observed). It is a GET link (review A5), labelled "Log out" since 6197baa. **Phase 4 part 1:** a POST button with the CSRF token; a GET is 405 (26bfc0b). **Phase 4 part 2:** the new session keeps the chosen language (c2cbb85). |
| Delete your account | Backend only | `UserServiceImpl.delete` | **Phase 3:** deletes a user without posts or comments with their profile row, atomically; a user who has content is refused with `UserHasContentException` (ef513b4, `doc/plan.md` phase 3). **Phase 5 part 2:** an admin deletes a user without content from the admin area (fb956a0); members still cannot delete their own account. |
| Drafts, publish later | Working | `postWrite.jsp:19-29`, `SendPostAction.java:87-89`, `PostServiceImpl.java:192-198`, `UserPostAction.java:62-65` | **On develop:** the editor saves a post as a draft (`p_published = 0`, no `p_publishedAt`). Drafts are hidden from the feed, category and tag lists and from other users' post lists, and shown in their author's "Posts" tab with no draft marker and a blank date. **Phase 1:** that tab is newest first, drafts by creation date (`PostRepositoryImpl.java:55-57`, 20fdb02). There is no way to publish a draft later from a screen (since e02aec7 `PostService.update` can: it dates the post when it is published), and anyone with the slug can read it (review F4). **Phase 4 part 1:** the editor publishes a draft later (`updatePost`). **Phase 4 part 2:** a draft shows its creation date and a "Draft" marker in its author's list and on its page, and it is 404 for everyone but its author and admins, also for commenting, editing and deleting (4a545ec, faf79d1). **Observed (phase 4).** **Phase 5 part 1 (546e94b):** scheduled publishing: a published post with a later date is hidden from every public list, its page, search and RSS until then, and appears by itself once the date has passed (no job runs; every query compares with the application's clock). **Observed (phase 5 part 1):** a post scheduled 75 seconds ahead appeared in the feed, on its page and in the feed afterwards. |

### 2.3 The roles in the schema: `user`, `writer`, `admin`

- **What exists.** The `user_role` table defines `admin`, `writer` and `user` (`create.sql:123-125`). Until phase 3 the code duplicated them in a hardcoded map; since 420ee1e it reads the table (review D7).
- **`user`.** Every registration gets this role (`UserServiceImpl.java:99`). The seeded `Andrey2008` has it too. No screen changes a user's role. `UserService.update` can since phase 3 (ef513b4).
- **`writer`.** Since e28a6a4 four seeded accounts have this role (`create.sql:144-151`), but there is no way to become a writer, and no capability is attached to the role. **Phase 8 part 3 (S15):** a member asks to become a writer from the settings or their own author page (`writerRequest`, `sendWriterRequest`, `post(MEMBER)`), and an admin approves it (`approveWriterRequest`, the same `u_ur_id` change as `changeRole`, applied on the member's next request) or declines it with an optional reason (`declineWriterRequest`).
  - **Judgement:** the name suggests "may publish posts".
- **`admin`.** One seeded account exists, and since phase 1 it can log in (e28a6a4, cf9aa7d). There is no admin page, action or link.
- **Phase 8 part 3:** admins moderate new members' comments (decision 11, S10): `adminComments` (`get(ADMIN)`) lists the waiting comments oldest first with Approve and Delete (`approveComment`, `deleteWaitingComment`, `post(ADMIN)`); and they decide requests to become a writer on `adminWriterRequests`. Writers do not moderate. **Observed** with curl: 403 for a member and a writer on every new admin page and action, 403 for a forged token, 405 for a GET of a POST action.
- **Phase 7 part 3:** admins pin a post to the top of the feed and unpin it from buttons on its page (`pinPost`, `unpinPost`, both `post(ADMIN)` with the CSRF token; 73bc234, S11). The feed lists the pinned posts the public sees first and marks them "Pinned"; a pinned draft or scheduled post stays hidden until readers may see it. **Observed:** 403 for a writer and without or with a wrong token, 405 for a GET, 404 for an unknown post.
- **Phase 5 part 2:** admins give roles from the admin area (`changeRole`, 1749047), never their own admin role and never the last admin's, and a role change applies to the user's next request (`AccountCheck`, 9ac6912).
- **Phase 4 part 1:** roles are checked centrally now (`AccessRule` per action, 26bfc0b): `user` may comment, `writer` may also write and manage their own posts, `admin` may also delete any post or comment. The rest of this section describes the state before.
- **Roles are never checked.** The role is loaded into the `User` object (`UserServiceImpl.java:143-150`). Apart from `UserServiceImpl.java:99`, which sets it, no action or JSP reads `userRole`. `AuthenticationFilter` (develop) is empty and not declared (review A10).
- **Result.** Every logged-in user has the same capabilities. "Write Post" is shown to all of them (`navbar.jspf:47-51`), and on develop any of them can publish (review A4). The editor page opens even without logging in, but submitting it then just redirects home without saving (observed).
- **Judgement:** keep the three-role model and make it real. It fits a small multi-author blog:
  - an admin manages users, categories and moderation;
  - writers publish;
  - users comment.

### 2.4 Backend capabilities that no screen uses

This table matters for effort estimates. "Works as written" means the method would do its job if an action called it today. Rows marked **Used on develop** are now called by a screen and are kept for reference.

| Method | Works as written? | What a screen would still need |
|---|---|---|
| `PostService.save` | **Used on develop** by `sendPost`. Yes: `createdAt` is set (review F3), and since phase 3 it is atomic with its tags (f65a3e9) and reports a taken title or slug as a validation error (61abac1) | Slug generation and a specific message (review F6) **Phase 4 part 1:** used with a generated slug and a specific "title taken" error (`TitleTakenException`). |
| `PostService.update` | **Phase 3:** yes (e02aec7): title, slug, content, category, published, tags; `updatedAt` set | An editor and an ownership check. Done: **Phase 4 part 1:** **used** by `updatePost`, with the author check in the action. |
| `PostService.delete` | **Phase 3:** yes, with the post's comments and tag links (343fcfa) | An ownership or admin check. Done: **Phase 4 part 1:** **used** by `deletePost` (author or admin). |
| `PostService.getAll` (`:63-78`) | Yes, but unordered and including drafts, and with 1 + 3N queries. **Unused on develop**: the feed uses `getLatestPost` | Nothing; delete it or use it for an admin list **Phase 5 part 2:** still unused. |
| `PostRepository.getLatestPost` (`PostRepositoryImpl.java:122-135`) | **Used on develop** by the feed. **Phase 5 part 1:** removed with the other list finders; every list uses `PostRepository.getPage` and `count` with a `PostFilter` (8424e22) | — |
| `PostRepository.getByTitle` (`:37-49`) | Yes | Useful for "title already taken" (`p_title` is UNIQUE, `create.sql:78`). Done: **Phase 4 part 1:** **used** by `PostService` for the "title taken" check. |
| `PostCommentService.save` (`PostCommentServiceImpl.java:89-113`) | **Used on develop** by `sendComment`. Yes; since e28a6a4 for any number of comments per user (review F2) | A trustworthy author (review A4, A5) **Phase 4 part 1:** the author is the session user, and blank text is refused. |
| `PostCommentService.update` | **Phase 3:** yes, the text only (ec4b0ba) | An editor and an ownership check |
| `PostCommentService.delete` (`:139-147`) | Yes | An ownership or admin check. Done: **Phase 4 part 1:** **used** by `deleteComment` (author or admin; new `getById`). |
| `PostCommentRepository.getByUserLogin` (`PostCommentRepositoryImpl.java:37-48`) | Yes | A simpler basis for the user's comments page (U11) **Phase 5 part 2:** **used** by the "Comments" tab (all of the user's comments in one query, oldest first). **Phase 7 part 2:** replaced by `getByUserId` (comments refer to their author by id, review G3; the login comes from a join). |
| `TagService.getAll` (`TagServiceImpl.java:39-46`) | Yes | A tag index page **Phase 5 part 2:** the tag index uses `PostService.getTagIndex` instead (counts of visible posts, one query); `getAll` stays unused. |
| `TagService.addPostTag` | Yes. It looks a tag up before creating it (review F2) and, since phase 3, runs in one transaction and reports failures (49d1b2f). `PostService.save` now links tags itself through the same helper | — |
| `TagService.save` / `update` / `delete` | Yes. Since phase 3 a taken title is a validation error (61abac1) and `delete` removes the tag's links first (49d1b2f) | Admin screens **Phase 5 part 2:** `delete` is **used** by the admin's tag page, with the new `rename` and `merge` (d220661). |
| `TagRepository.removePostTag` (`TagRepositoryImpl.java:80-88`) | Yes | The post editor |
| `CategoryService`, six methods (`CategoryServiceImpl.java:37-94`) | Yes, except `delete` while posts use the category (`create.sql:88-90`), which the database refuses (a 500 once a screen calls it). Since phase 3 a taken slug is a validation error (61abac1). **On develop** the service is instantiated and `getBySlug` is used by `sendPost`; **since 845b994** `relatedPost` also calls it (and `TagService.getByTitle`) to answer 404 for an unknown category (or tag). The other five are unused | Admin screens; a dynamic navbar and editor select (U10) **Phase 4 part 1:** `getAll` fills the editor's select. **Phase 5 part 2:** `getAll` is cached and fills the navbar (69ee5d8); the admin's category page uses the new `create` and `rename` and `delete`, which reports a category in use as `CategoryInUseException` (10ae8be). |
| `UserService.getByEmail` (`UserServiceImpl.java:225-238`) | Yes. **Phase 1:** an unknown email returns an empty `Optional` (845b994; review B10). No screen calls it | Nothing; password reset (N7) would use it |
| `UserService.update` / `changePassword` | **Phase 3:** yes (ef513b4); `changePassword` hashes the password (cf9aa7d, review A2) | A settings form (U7) **Phase 5 part 2:** the settings page uses the new `updateProfile`, `changeAccount` and `changePassword(id, current, new)`; the admin's password reset uses `changePassword(user, password)`. `update(User)` stays unused by screens. |
| `UserService.delete` | **Phase 3:** yes for users without posts or comments; others are refused (ef513b4) | An admin screen, and removing content first **Phase 5 part 2:** **used** by the admin's `deleteUser` (fb956a0). |
| `UserInfoService.update` (`UserInfoServiceImpl.java:58-66`) | Yes, if the object was loaded first. Since phase 3 no production class uses `UserInfoService`; `UserService.update` changes the profile row | Nothing; delete it (plan phase 7) |

## 3. The application as written (UI review)

Layout and appearance are read from the JSPs and CSS, and are marked **Inferred** where they go beyond what the code states. The phase 0 run checked responses and HTML, not visual rendering, so what it confirmed is marked **Observed**. Until phase 1 one caveat applied to all of section 3: every page rendered in quirks mode (review B4, observed: the `<link>` tags preceded the doctype). **Phase 1:** fixed in 0ac36f1. The stylesheet links (`fragment/style.jspf`) are now included inside `<head>`, after the doctype, so pages render in standards mode as the CSS assumes.

### 3.1 Pages and layout

**Shared layout.** Templated pages use `tags/base.tag:12-26`:
- a dark header bar with the "Blog" title and the language menu (`fragment/header.jspf`, `css/main.css:33-67`);
- a white navbar that sticks to the top when scrolling (`main.css:87-93`);
- a content column with 20% margins on each side (`main.css:54-56`);
- a dark footer 100px high that repeats the "Blog" title (`main.css:210-220`).

**Inferred:** a centred single column about 60% of the window wide, with grey page background and white cards. Fonts are Georgia for body text and Roboto Slab from Google Fonts for the header and navbar (`fragment/style.jspf:2-4`, `main.css:29,35,96`).

**Phase 5 part 3:** the same look, rebuilt mobile first: skip link, header (the blog's name as a link, the language menu), navbar (a "Menu" disclosure below 48em), `<main>` with the page's one `<h1>`, footer (name and RSS link); a column of at most 60rem with a 16-px gutter (24 px on wide screens); Roboto Slab (400 and 600) served from `fonts/roboto-slab/` for headings and controls, Georgia for text. **Observed (phase 5 part 3):** screenshots in both languages and both widths.

| Page | Reached by | Shows |
|---|---|---|
| `main.jsp` (feed, category, tag) | Logo, "Feed", category links, tag links | Post cards (`post.jspf:6-62`): author link, date (**phase 4 part 2:** localised, `format:date`), title, tags, the category as a bordered box a quarter of the card wide (`main.css:180-188`), a 400-character excerpt (`post.jspf:49`) and a "More" button. An empty list says "No posts here yet." (`post.jspf:2-3`, 845b994). |
| `postDetail.jsp` | Card title or "More" | Author, timestamp, title, full text, tags, a category label and plain link, then (develop) a comment form for logged-in users, "Comments:N" and the list of comments. No previous/next or related posts. |
| `userProfile.jsp`, `userHome.jsp` | Author links; your own login in the navbar | Both pages are identical: only the user card (`userDetail.jspf`). |
| `userPost.jsp` | "Posts" tab | The user card plus the post list (drafts included for their author). |
| `userComment.jsp` | "Comments" tab | The user card plus one box per comment, headed by the post title, or "No comments yet." (845b994). The box is styled inline (`userComment.jsp:14-15`). **Phase 4 part 2:** one box per post (class `comment-post`) with its title, author and the user's comments, each linked to the comment on the post; its own empty message (13434f5). |
| `postWrite.jsp` | "Write Post" | **On develop:** draft/publish select, category select, slug, title, a text area 500px high, a tags field and a "Save" button. The fields are styled in `main.css:243-277` (the comment form in `:278-291`); the form's rows are still styled inline (`postWrite.jsp:3,18,31,47-60`). |
| `login.jsp`, `signUp.jsp` | "Log in", "Sign up" | A standalone centred card (`css/login.css:24-34`). No header, navbar or footer. **Phase 4 part 2:** the language menu at the top right of the card, and links home (and, on sign-up, to log-in) below it (6297156, 6db683f). |
| `notFound.jsp` | An unknown action or URL (04bddb2); a missing post, user, category or tag (845b994) | **Phase 1:** HTTP 404 inside the normal layout: "Page not found", one sentence and a link to the home page (`notFound.jsp:1-14`). |
| `error.jsp` | Any failure while a request is handled, including a database that is down (fb0266c) | **Phase 1:** HTTP 500 inside the normal layout: "Something went wrong", one sentence and a link to the home page (`error.jsp:1-14`). No stack trace. |

No settings page, admin page, search results or about page exists. (The 404 and 500 pages were added in phase 1.)

### 3.2 Navigation map

```mermaid
flowchart TD
    NAV["Header and navbar<br/>(every page except log-in and sign-up)"]
    LIST["Post list: main.jsp<br/>feed, category, tag"]
    POST["Post page: postDetail.jsp<br/>with comment form when logged in"]
    USER["User pages: card and tabs<br/>userProfile, userHome, userPost, userComment"]
    WRITE["Editor: postWrite.jsp"]
    LOGIN["Log in: login.jsp<br/>no header, no link home"]
    SIGNUP["Sign up: signUp.jsp<br/>no header, no links"]
    NOTFOUND["Page not found: notFound.jsp<br/>HTTP 404, link home"]
    ERR["Something went wrong: error.jsp<br/>HTTP 500, link home"]

    NAV -->|"logo, Feed"| LIST
    NAV -->|"Development, Administration, Design"| LIST
    NAV -->|"Log in (anonymous)"| LOGIN
    NAV -->|"Sign up (anonymous)"| SIGNUP
    NAV -->|"own login (logged in)"| USER
    NAV -->|"Write Post (logged in)"| WRITE
    NAV -->|"Log out (logged in)"| LIST
    LIST -->|"title, More"| POST
    LIST -->|"author"| USER
    LIST -->|"tag, category"| LIST
    POST -->|"author, commenter"| USER
    POST -->|"tag, category"| LIST
    POST -->|"Send comment"| LIST
    USER -->|"Profile, Posts, Comments tabs"| USER
    USER -->|"post title on Posts or Comments tab"| POST
    WRITE -->|"Save: new title and slug"| LIST
    WRITE -.->|"Save: taken title or slug"| ERR
    WRITE -.->|"author link above the form"| NOTFOUND
    LOGIN -->|"Create an Account"| SIGNUP
    LOGIN -->|"submit: right email and password"| LIST
    LOGIN -->|"submit: otherwise, with a message"| LOGIN
    SIGNUP -->|"submit: new account"| LIST
    SIGNUP -->|"submit: taken or invalid, with a message"| SIGNUP
    NOTFOUND -->|"Go to the home page"| LIST
    ERR -->|"Go to the home page"| LIST
```

Dotted arrows are links or form submissions that end in an error or a misleading page. Since phase 1 a post, user, category or tag that cannot be found leads to `NOTFOUND` (845b994), and any failure, including a database that is down, leads to `ERR` (fb0266c); see 3.4. On develop, "Profile settings", a commenter who was not a registered user, any second comment and every log-in and sign-up ended in HTTP 500 or a misleading page; phase 1 removed those arrows.

**Dead or misleading UI.**
- **A navbar link that crashes.** **Phase 1:** resolved. "Profile settings" linked to the unregistered `changeSettings` (HTTP 500, review B1); it is now inside a JSP comment (`navbar.jspf:38-46`, 60910d8), and any unknown action answers 404 (04bddb2). **On develop** "Feed" works.
- **Labels that show raw keys.** **Phase 1:** resolved in 6197baa. The log-out link, the editor labels, the comment button, "no comments" and the category label on the post page showed `???blog.…???` (review B9).
- **The footer link does not go home.** It is `<c:url value='' />` (`base.tag:24`), which produces `href=""`.
  - **Inferred:** clicking it reloads the current page.
  - **Phase 4 part 2:** resolved in 6db683f; it links to the home page like the header.
- **The stylesheet `css/style.css` does not exist.** **Phase 1:** resolved in 0ac36f1, which removed the link from `base.tag`. (Observed 2026-11-16 before that: the request was a 404.)
- **The editor's author link is empty.** `postWrite.jsp:6-10` prints your login, but the link carries `${post.userLogin}`, which `WritePostAction` never sets; since 845b994 it leads to the 404 page. **Phase 1:** the hardcoded "Today 15:34", which sat inside an HTML comment, is gone (52b1bc8).
- **After saving, you land on the home page.** Both the editor and the comment form redirect to `/blog` (`SendPostAction.java:101`, `SendCommentAction.java:61`) rather than to the post. **Phase 4 part 1:** resolved; both go back to the post (a draft to its author's list).
- **"No tags>".** A stray `>` in `tag.jspf:3` prints that text on every untagged post (observed as "No tags >"). **Phase 4 part 2:** resolved in 6db683f; the text is a message key since 6297156.
- **"Log in" next to "Sign in".** **Phase 1:** resolved in 7cd9bab. The registration label is now "Sign up" (`messages_en:12`); the Russian labels ("Войти" / "Регистрация") were already clear.
  - **Judgement (the reason for the change):** in English UIs "sign in" means log in.
- **"Administration" is a category.** The navbar label (`messages_en:7`) refers to the category titled "Admin" (`create.sql:157`).
  - **Judgement:** next to the account links it reads like a link to an admin area.
- **The log-in and sign-up pages are dead ends.** The log-in page links only to sign-up (`login.jsp:38-43`). The sign-up page has no links at all (`signUp.jsp:16-43`). Neither page links back to the blog. (The 404 and 500 pages do.) **Phase 4 part 2:** resolved in 6db683f: both link home, sign-up links to log-in, and both have the language menu.
- **The navbar never marks the current page or category.** No "active" style exists in either stylesheet.

### 3.3 Forms

- **Log in** (`login.jsp:24-37`):
  - email (`type="email"`) and password fields, both with correctly associated labels from the bundle (`:25-30`), and both `required` (develop);
  - if the login fails, the email is not kept, because the input has no `value` (`:26`);
  - **Phase 1:** the failure message is a message key, "Wrong email or password." in English or Russian, the same for an unknown email, a wrong password and an empty field (`LoginAction.java:65-70`, `login.jsp:31-35`, 4868ab0). On develop it was English text set in Java: "Invalid data" or "Wrong password or login";
  - no "forgot password", no "remember me".
- **Sign up** (`signUp.jsp:25-40`):
  - **Fields.** Email, login and password, all `required` (develop).
    - The email field is `type="text"` (`:27`), so the browser does not check the format.
    - Its label points at the login field (`for="login"`, `:26`), which leaves the email input unlabelled.
    - **Phase 4 part 2:** both resolved in 6297156: `type="email"` and `for="email"`.
    - **Phase 1:** the login field's name `login` is now the parameter the action reads (`SignUpAction.java:54`, 033e0f1, review B8). On develop the action read `userLogin`, so the form could not succeed.
  - **Missing fields.**
    - No password confirmation.
    - No name or surname fields, although the user card displays exactly those (`userDetail.jspf:4`).
  - **Validation.**
    - **Phase 1:** the server enforces the 50-character limits of `u_email` and `u_login` (`create.sql:57-58`), requires something@something without whitespace for the email, and rejects a login with surrounding whitespace or control characters (`ValidationUtil.java:32-56`, b3d0db3). The form itself still checks only that the fields are filled in (no `maxlength`).
    - **Phase 1:** a taken email, a taken login and invalid input each get their own message in English or Russian (`SignUpAction.java:58-68`, f291ff4). On develop one English message, "user with that email|login exists", covered both conflicts.
- **Editor** (`postWrite.jsp:15-62`):
  - **Fields (develop).** Draft/publish, category, slug, title, body and tags.
    - The category select lists the three hardcoded slugs (`:35-45`).
    - The slug is optional in the form but must be unique in the database (review F6); nothing generates it.
    - Tags are one text field split on whitespace (`SendPostAction.java:84`).
    - The 75-character title limit (`create.sql:78`) is not enforced.
  - **The body is never empty.** The text area's initial content is the message `blog.text` plus "..." (`:54`); since 6197baa that renders as "Text..." (on develop `???blog.text???...`, review B9), and it is submitted unless deleted.
  - **Errors are never shown.** The action sets `write_failure` (or the misspelt `write_faqilure`) and `failure_message`, which the page does not display (review B11).
- **Comment** (`postDetail.jsp:54-64`, develop): one text area that starts with "...", and a button labelled "Send" (since 6197baa; on develop `???blog.send???`).
- **No form anywhere** keeps the user's input after an error or shows an error next to the field it concerns. `required` is used on the log-in and sign-up fields and the editor's title only.

### 3.4 Feedback, errors and empty states

- **One message for everything.** **Phase 1:** resolved (845b994, fb0266c; review B6). On develop "Some error happened. No posts..." (`post.jspf:3`) was shown for an empty database, an empty or unknown category or tag, missing parameters, a database error, a user with no posts, and an unknown post slug or user. Now:
  - an empty list says "No posts here yet." (`post.jspf:2-3`) or, on the "Comments" tab, "No comments yet." (`userComment.jsp:4-6`);
  - a missing or unknown post slug, user login, category or tag answers 404 with the "Page not found" page, through `Action.notFound` (`Action.java:31-34`);
  - a database or other error is logged and answered with 500 and the "Something went wrong" page (`Controller.java:47-55`, `web.xml:104-107`).
- **Unknown action, unknown URL.** **Phase 1:** an unknown action name answers 404 (`ActionFactoryImpl.java:57-63`, `Controller.java:36-40`, 04bddb2), and so does any unknown URL (`web.xml:98-101`). On develop an unknown action, and also an unknown login or a user without a `user_info` row on the profile, posts, comments and home pages, and an unknown email at log-in, gave Tomcat's 500 page with a stack trace (review B1, B10, A6).
- **Database down.** **Phase 2:** the application deploys while the database is down and answers every page that needs it with the 500 page until the database is back, then works without a redeploy (ae07432, fa53cb2, cd467cc). **Observed after phase 2:** with MySQL stopped, or down when the application started, every such page was the 500 page with no stack trace; with the database container paused, requests ended on the 500 page after 10 to 14 seconds (2b11202) and worked again once it was resumed.
- **Post page.** **Phase 1:** the unreachable "Some error happened. No post..." branch was removed (845b994). The comment block is outside the post card (`postDetail.jsp:47-102`), but the page is no longer rendered without a post.
- **User card.** It has no empty-state check (`userDetail.jspf:4-7`), but no action renders it without a user.
- **User's comments page.**
  - The "No comments yet" branch inside the loop (`userComment.jsp:9-11`) can never run. Every post in that list comes from a join on the user's comments (`PostRepositoryImpl.java:111-120`), so it always has at least one.
  - **Phase 1:** a user with no comments gets "No comments yet." (`userComment.jsp:4-6`, 845b994). On develop they got the card and nothing below it.
- **Log-in and sign-up failures.** These are the only messages shown on a form, through `failure_message` (`login.jsp:31-35`, `signUp.jsp:34-38`). **Phase 1:** they are message keys, in both languages (4868ab0, f291ff4).
- **No confirmations.** Nothing confirms a registration, a login, a saved post or a comment; each redirects home silently.

### 3.5 Consistency between pages

- **Two page shells.** The templated pages use `main.css`. The standalone log-in and sign-up pages use `login.css`, and get `main.css` as well, since 0ac36f1 through `style.jspf` (`login.jsp:11-12`, `signUp.jsp:12-13`); on develop it came from the prelude.
- **Inline styles.** `postWrite.jsp` (its rows and buttons), the comment form (`postDetail.jsp:58,61-62`) and `userComment.jsp:15` are styled inline, and so are several navbar items (`navbar.jspf:6,27,30,32,47,54,57,61`; also `:40`, inside the hidden "Profile settings" item). Everything else uses classes. **Phase 5 part 3:** none is left; styles are in `css/main.css` and `css/login.css` only, and `ViewStructureTest` fails on a `style` attribute or element.
- **The category looks different on different pages.** On cards it is a bordered box (`main.css:180-188`). On the post page it is a plain unstyled link with a label (`postDetail.jsp:33-43`). **Phase 5 part 3:** the same rounded box on both.
- **Profile and My page are identical**, and on either page the "Profile" tab points to the page you are already on.
- **Timestamps** are printed raw everywhere (`post.jspf:20`, `postDetail.jsp:15,90`, `userComment.jsp:37`). A draft in its author's list has no date at all. **Phase 4 part 2:** every date goes through `format:date`, and a draft shows its creation date with a "Draft" marker (90bcdbe).
- **Page titles** are a mix:
  - localised on log-in, sign-up and, since phase 1, the 404 and 500 pages (`notFound.jsp:1-2`, `error.jsp:1-2`);
  - fixed English elsewhere ("Blog" `main.jsp:1`, "Write Post" `postWrite.jsp:1`); **phase 4:** both are message keys (the editor's in part 1, "Blog" in 6297156);
  - the post title or the user's login on the remaining pages. (On develop they were blank when that object was missing; since 845b994 such requests get the 404 page instead.)
  - **Phase 5 part 3:** every title is "<page> — Blog" (`blog.pagetitle`), localised: the category or tag of a list, "writer: Posts" on a user's tabs, the form's or error's name; the feed is "Blog".
- **Two `<h1>Blog</h1>` per page**, one in the header (`header.jspf:3`) and one in the footer (`base.tag:24`). The post title on its own page is an `<h2>` (`postDetail.jsp:20-22`). **Phase 5 part 3:** resolved (18d8d8d). The blog's name is a link in the header and the footer; every page has one `<h1>`: the post's title, the user's name, the list's name ("Latest posts", the category, "Posts tagged …"), the form's or error's title; Markdown headings in a post start at `<h2>` (e279e62). `ViewStructureTest` checks it on every branch of every page.
- **"Comments:3"** is printed with no space after the colon (`postDetail.jsp:69`). **Phase 4 part 2:** "Comments: 3" (6297156).

### 3.6 Responsiveness

- **No mobile support in the code.**
  - No page has `<meta name="viewport">`.
  - Neither stylesheet has an `@media` rule.
  - The content column is always 60% of the window (`main.css:54-56`).
  - The log-in card is a fixed 450px (`login.css:28-34`).
  - Navbar items float left and right (`main.css:98`, `navbar.jspf:27,32,47,54,61`).
- **Inferred:**
  - Phones lay the page out at a desktop width and zoom out, so text is small.
  - Adding a viewport tag alone would make the column about 60% of a phone screen. The 450px card would then overflow, and the floated navbar would wrap unpredictably.
  - The language menu opens only on hover (`main.css:69-71`). How a tap behaves depends on the mobile browser.
- **Observed (phase 5 part 3, before the change):** in a 360-px-wide Chromium, the feed, post, category and search pages were 900 px wide (a long title in a column 216 px wide), the tag index 507, the log-in and sign-up cards 450 and the admin's users 796–922; the navbar floated into five ragged rows.
- **Phase 5 part 3: resolved** (18d8d8d). A viewport meta tag on every page; a fluid column with a 16-px gutter; below 48em the navbar's items are behind a "Menu" `<details>` (shown while it is open, with `:has()`; a browser without `:has()` shows them wrapped) and stacked with 44-px rows, the sticky navbar only on wide screens; long words, links and titles break (`overflow-wrap: anywhere`); code blocks and the admin tables scroll inside their own box; images fit; the log-in and sign-up card is at most 28rem and fits 320 px; form fields are full width at 16 px (no zoom on focus). **Observed (phase 5 part 3):** no page view of the 100 checked is wider than the screen (`scrollWidth <= innerWidth`), with posts that have a 75-character unbroken title, an 80-character word, a long link, a long code line, a 1,600-px image and long tags.

### 3.7 Accessibility basics

- **No page language.** `<html>` has no `lang` attribute (`base.tag:7`, `login.jsp:4`, `signUp.jsp:4`), although the UI and the posts come in two languages.
  - **Inferred:** screen readers will read one of the two languages with the wrong pronunciation.
  - **Phase 4 part 2:** every page has `<html lang>` from the session language (6297156). A post written in the other language is still not marked (S9). **Phase 8 part 4:** it is (e1e20ae): its title and text carry `lang`, and lists can be filtered by language (0c99dad).
- **Keyboard users cannot change language.** The menu's links are `display:none` until hover (`main.css:69-79`), and the trigger is a plain `<span>` (`language.jspf:2-4`).
  - **Inferred:** hidden elements cannot receive focus, and a span is not focusable.
  - **Phase 5 part 3: resolved.** The menu is a `<details>` whose `<summary>` opens it with a click, a tap, Enter or Space; the current language is marked (`aria-current`, a check mark and bold). **Observed:** Tab reaches it after the skip link and the blog's name, Enter opens it, Tab reaches both languages, Enter switches and returns to the page, at both widths, logged out and in.
- **Text contrast.** These ratios were computed from the CSS colours with the WCAG formula; normal-size text needs 4.5:1.
  - Navbar links, `#909090` on white: 3.2:1 (`main.css:101`).
  - The hover colour `#00f0ee` on white: 1.4:1 (`main.css:16-18,104-106`).
  - The "More" button on hover, white on `#00f0ee`: 1.4:1 (`main.css:205-208`).
  - The `@login` on the user card, `#ce3ff1`: 3.8:1 (`main.css:131-134`).
  - Ordinary links, `#555` on white: 7.5:1, which is fine.
  - **Phase 5 part 3: resolved.** New colours, each pair computed and listed at the top of `main.css`: text 15.8:1, muted text 6.4:1 (5.8 on the grey page), links 7.4:1 (6.7), white on the header 11.5:1, the RSS link 6.1:1, errors 6.5:1, success 5.1:1 (4.6 on grey), form-control borders 4.6:1, the focus outline 6.4:1 (yellow 8.0:1 on the dark header); hover darkens instead of turning cyan. axe-core's `color-contrast` check found nothing (before: 92 of 100 page views).
- **Links are not underlined** (`main.css:11-14`). Only their grey colour sets them apart from body text. **Phase 5 part 3:** links are underlined; only the navbar, the blog's name, post titles, tabs and button-like links are not, and they are not in running text (axe `link-in-text-block`: 42 page views before, none after).
- **No landmark elements.** Every region is a `<div>`; the code has no `nav`, `main`, `header`, `footer` or `article` element. The heading structure is the one described in 3.5. **Phase 5 part 3:** `header`, `nav` (named "Main menu"; the admin, user-tab and pagination navs are named too), `main id="main"` and `footer` on every templated page, `main` on log-in and sign-up, a "Skip to content" link first on every page; posts and comments are `article`s, the comments a `section`.
- **Forms.**
  - The sign-up email field has no label of its own (3.3), and error messages are not tied to the field they concern.
  - **On develop:** the editor's slug, title, body and tags fields and the comment box have no label, only placeholders or default text.
- **Phase 5 part 3 (forms):** every field has a visible `<label for>` (the editor's title, text and tags, the comment box and the new-category field had none; the search box has a visually hidden one), required fields say "(required)" after the label and carry `required`; the message of a refused form is above it with `role="alert"` and an id, and the fields it concerns have `aria-describedby` and `aria-invalid` (log-in, sign-up per field, comment, editor title or date, the three settings forms); the log-in form keeps the typed email; buttons are `<button>`s (log-out, delete, search, admin actions), links are links; every control gets a 3-px focus outline. `ViewStructureTest` checks labels and the "(required)" mark in the source.
- **Other browsers (phase 6 part 2).** The pages were checked in Firefox 159 and WebKit 27.2 as well as Chromium (`src/test/browser/`, `doc/plan.md` phase 6, item 4): no page wider than the screen, no axe-core violation, the keyboard paths and the phone "Menu" (`:has()`) work in all three. Two differences were fixed: placeholders below 4.5:1 in Firefox (3.5:1) and WebKit (2.4:1) now use the muted text colour (6.4:1), and the admin's users table no longer scrolls at desktop width. **Found and open:** repeated buttons and links (a comment's "Delete", the post's "Edit" and "Delete", the admin table's row buttons) do not name what they act on, which a screen-reader user listing controls cannot tell apart (review B13). No screen reader was used then; the owner walked `doc/screen-reader-checklist.md` on 2026-12-13 and every step passed.
- **What is fine:**
  - user content is escaped everywhere, since fc0ee72 the navbar login too (review A3);
  - the log-in form's labels are correct;
  - default focus outlines are not removed (since phase 5 part 3 a stronger one is drawn on every control).

### 3.8 Localisation (English and Russian)

- **The bundles.** Each has 43 keys, in the same order (`messages_en:2-54`, `messages_ru:4-56`). Develop added `blog.notregistered` and `blog.accountcreate` (20 keys). **Phase 1** added the 13 keys the develop pages used (6197baa) and 10 for the new pages and messages: `blog.notfound`, `blog.notfoundtext`, `blog.tohome` (04bddb2), `blog.servererror`, `blog.servererrortext` (fb0266c), `blog.noposts` (845b994), `blog.loginfailed` (4868ab0), and `blog.emailtaken`, `blog.logintaken`, `blog.signupinvalid` (f291ff4); 7cd9bab renamed `blog.signin` to `blog.signup`. They cover:
  - navbar and menu labels;
  - "More";
  - the profile tabs;
  - the form titles, the email, login and password labels, and the log-in page's "Not registered? Create an Account";
  - the editor's and comment form's labels;
  - the 404 and 500 pages, the empty states, and the log-in and sign-up failures.
- **All 43 keys are used** in a JSP or as a `failure_message` value in an action. `blog.profsettings` is used only by the hidden "Profile settings" link, so it is not rendered. **Phase 1:** `MessageBundlesTest` (6197baa) checks that both bundles have the same keys and contain every `blog.*` key used in the views and the Java code. On develop 13 keys were missing (review B9).
- **Russian.** **Phase 1:** `blog.userLogin` is translated ("Логин", 6197baa); on develop it was "Login". `blog.email=Email` is the same in both, which is acceptable.
- **Phase 4 part 2: no hardcoded English is left** (6297156). The strings below became the keys `blog.name`, `blog.tags`, `blog.notags`, and the placeholders use `blog.email` and `blog.userLogin`; the messages set in Java were keys since part 1. `MessageBundlesTest.testViewsHaveNoHardcodedText` (18dc866) fails on letters a JSP, fragment or tag file prints outside tags, actions and EL, or in a literal placeholder, title, alt or aria-label, an input button's value or the layout's `htmlTitle`; it cannot see text printed by scriptlets or quoted EL strings. The Russian bundle has no English value left: `blog.email` and the messages that said "email" are translated ("электронная почта"). The "Blog" brand is "Блог" in Russian. The list as it stood after phase 1:
- **Hardcoded English (complete list after phase 1):**
  - **Lists and posts:** `tag.jspf:3,6`; the comment box's "..." (`postDetail.jsp:59`). (845b994 moved `post.jspf:3` and `userComment.jsp:7` into the bundles and removed `postDetail.jsp:5`.)
  - **Form placeholders:** "Email" (`login.jsp:26`, `signUp.jsp:27`) and "Login" (`signUp.jsp:29`).
  - **Page titles:** `main.jsp:1`, `postWrite.jsp:1`.
  - **Messages set in Java:** `SendPostAction.java:80,95` and `SendCommentAction.java:55`, which no page displays (review B11). (The log-in and sign-up messages became message keys in 4868ab0 and f291ff4.)
  - The "Blog" brand in the header and footer is reasonably left as it is.
- **Category names mix languages.** Category titles come from one database column in one language (`c_title`, `create.sql:156-158`) and appear on post cards (`post.jspf:43`) and the post page (`postDetail.jsp:40`). The navbar and the editor's select, by contrast, use translated keys.
  - **Inferred:** in Russian the navbar says "Разработка" while the cards say "Development".
  - **Phase 4 part 2:** resolved in 6297156. The navbar, the cards, the post page and the editor's select all name a category through the key `blog.category.<slug>` (`format:category`), falling back to the stored title for a category the bundles do not have; categories added later need their keys, or show their one-language title (U10).
  - **Phase 7 part 2:** the keys are gone (b0023c9): every category has an English and a Russian title in the database, edited in the admin area, and every page shows the one of its language (the RSS feed the English one; review G4).
- **Dates are never localised.** No `fmt:formatDate` is used anywhere. **Phase 4 part 2:** resolved (90bcdbe); see 3.9.
- **The language choice is fragile.** It lives only in the session.
  - It defaults to `en` (`LocaleFilter.java:32-34`); pages reached without `LocaleFilter`, such as the 404 page for an unknown URL, fall back to `en` too (`fragment/base.jspf:8`, 04bddb2).
  - **Phase 4 part 2:** it survives log-out (c2cbb85), only `en` and `ru` are accepted, the first `?language=` of a session no longer redirects to itself forever, and a switch after a failed form goes back to the last page shown by GET instead of replaying the POST (37f518c).
  - **Phase 7 part 2:** an anonymous reader has no session until choosing a language (81f34e5); the language links name the page they are on, so the switch returns there; a 404 for an unknown URL is in the session's language too (it reads the session without the filter).
  - It ignores the browser's language.
  - It is forgotten when the session expires.
  - **Phase 1:** the Russian bundle is ASCII with `\uXXXX` escapes (6197baa), so it reads correctly on the declared Java 8 runtime as well; `MessageBundlesTest` checks that it decodes as ISO-8859-1 (review B7). On develop it was raw UTF-8, which rendered correctly on JDK 25 (observed 2026-11-16) but not on Java 8.
- **Posts are shown in whatever language they were written.** The seed has two Russian and two English posts (`create.sql:162-183`), and every post is shown whatever the UI language.
  - **Judgement:** acceptable for now; see S9.
  - **Phase 8 part 4 (S9):** every post states its language; every list still shows both by default, with a filter by `?lang=` that the reader chooses (not the UI language, since many readers read both), and a post in the other language is marked with `lang`.

### 3.9 How content is presented

- **Dates.** Timestamps are `java.sql.Timestamp` printed through `c:out`.
  - **Observed (2026-11-16):** they appear in `Timestamp.toString()` form, for example `2026-11-16 18:11:27.0`.
  - **Phase 1/2:** they are stored as UTC and shown in the server JVM's time zone (5cec53c, de8d0db; observed with the JVM in UTC+3).
  - **Phase 4 part 2:** `format:date` (`tags/format/date.tag`, 90bcdbe, 43db0e5) prints them with `fmt:formatDate` in the session's language, long date and short time, always in UTC and followed by the zone, inside a `<time datetime>` element. **Observed (phase 4):** "July 8, 2014, 4:38 PM UTC" and "8 июля 2014 г., 16:38 UTC".
- **Paragraphs are lost.** The post body is printed into a single `<p>` (`postDetail.jsp:25-27`), and no CSS rule preserves line breaks: `white-space` appears in neither stylesheet.
  - **Inferred:** multi-paragraph posts, which the seed posts are (`create.sql:163-165`), run together as one block. Comments behave the same way.
  - **Phase 4 part 2:** resolved in b747c29. The EL function `blog:paragraphs` (`view/TextFormat.java`) escapes the text and makes a `<p>` of each block between blank lines and a `<br>` of each single line break; post bodies, card excerpts and comments use it. **Observed (phase 4):** the seed posts' line breaks and a comment's paragraphs are kept, and markup in a comment is shown as text.
- **Plain text only.** No links, images, code blocks or emphasis. `c:out` escapes HTML, which is the safe default.
  - **Phase 5 part 1:** post bodies are Markdown (7b76ba7): `blog:markdown` (`view/Markdown.java`, commonmark-java 0.21.0) renders headings, emphasis, code, links, lists, quotes and images, escapes raw HTML and empties links to schemes other than http, https and mailto; single line breaks stay `<br>`, so the seed posts read as before (one asterisk of the first seed post is escaped). Cards and the RSS feed show a plain-text excerpt (`blog:excerpt`). Comments stay plain text. **Observed (phase 5 part 1):** a post with headings, a list, code and a link rendered as such; a post with `<script>`, an `onerror` image and `javascript:` and `data:` links showed the markup as text and empty links.
- **Slugs.** The seed slugs are numbers (`'228603'`, `create.sql:165`). **On develop** the author types the slug in the editor (`postWrite.jsp:47-49`); no code generates one. Post URLs look like `/blog/controller?action=postDetail&postSlug=228603`.
  - **Judgement:** not memorable and not search-friendly. Writing posts (U3) needs slug generation anyway.
- **Post cards** show neither a comment count nor a reading time.

## 4. Missing functionality

Sizes are rough:
- **Small:** up to about a day; one action and/or page plus small service changes.
- **Medium:** a few days; several actions or pages, a schema change, or it depends on fixing a defect from `doc/review.md` first.
- **Large:** a week or more, or new infrastructure such as an SMTP server or file storage.

The sizes assumed that review stage 1 was done: the seed loads, sign-up and log-in work, there is error handling, and the missing message keys exist. **Phase 1 did that** (e28a6a4..52b1bc8), so the sizes now stand as they are. Ids U, N and S below belong to this document and do not clash with the ids in `doc/review.md`. Each item says what develop already provides and, under **Status after phase 2**, what phases 1 and 2 did.

### 4.1 Intended but unfinished

**U1. Log in and log out.**
- **What:**
  - a working log-in;
  - a log-out link and action;
  - after logging in, return to the page you came from.
- **On develop:** log-out exists (`LogoutAction.java:28-35`, `navbar.jspf:32-37`); its label key was missing (review B9) and it is a GET link (review A5).
- **Status after phase 2:** mostly done. Log-in works (cf9aa7d, 4868ab0, e28a6a4), the session id changes on log-in (4868ab0), and the log-out label exists (6197baa). Left: return to the page you came from, and log-out by POST (review A5).
- **Why:** members could not come back to the site before phase 1.
- **Evidence:** `LoginAction` and `login.jsp` failed on develop (review A2, B10); both findings were fixed in phase 1.
- **Builds on:**
  - the `login` session attribute;
  - the navbar's logged-in branch (`navbar.jspf:25-52`);
  - `LocaleFilter` already records the last visited URL in `latest` (`LocaleFilter.java:44`), which a return-to-page redirect can reuse (dropped in cloud phase B part 3: the language links and log-in links name their page in `target`).
- **Size:** small (now only the return-to-page redirect).

**U2. Registration that works, reports failures and checks input.**
- **What:**
  - make the form submit successfully (review B8);
  - show "login taken", "email taken" and "invalid email" separately and in both languages;
  - ask for the password twice;
  - optionally ask for name and surname;
  - rename "Sign in" to "Sign up".
- **On develop:** failures were reported through `signin_failure` and `failure_message`, a taken email or login was detected before inserting, and a failed sign-up no longer logged anyone in (review A1). `JoinAction`, whose purpose was unclear, is gone.
- **Status after phase 2:** done, except the password confirmation and the optional name and surname. The form submits (033e0f1); "email taken", "login taken" and invalid input are reported separately in both languages (`SignUpAction.java:58-68`, `UserServiceImpl.java:186-196`, f291ff4); email and login are checked against the schema (`ValidationUtil.java:32-56`, b3d0db3); "Sign in" is "Sign up" (7cd9bab).
- **Evidence:**
  - `ui_name` and `ui_surname` exist (`create.sql:48-49`) and are displayed (`userDetail.jspf:4`), but nothing sets them for a new account.
- **Status after phase 5 part 2: done** (d7dec0e): the password is typed twice, and different copies bring the form back with a message and the typed email and login. The optional name and surname are on the settings page instead (U7).
- **Size:** small (now only the password confirmation and the name fields).

**U3. Writing posts.**
- **Status after phase 4 part 1: done** (430d9cd, 23eb6fa, d674fb4): slug from the title with transliteration and numbering, "title already taken" on the form, failures shown with the input kept, categories from the database, redirect to the new post (a draft to the author's list); only writers and admins may write (26bfc0b).
- **What:** make "Write Post" publish reliably. The editor needs:
  - a slug generated from the title (with Cyrillic transliteration, since half the content is Russian);
  - a "title already taken" check and messages on the form;
  - categories from the database;
  - a redirect to the new post afterwards.
- **On develop:** `SendPostAction.java:49-102` saves the post through `PostService.save`, which sets `createdAt` (`PostServiceImpl.java:188-206`). The editor has a category select, a tags field and a draft/publish choice (`postWrite.jsp:19-58`). The slug is typed by hand (review F6) and errors are not shown (review B11).
- **Status after phase 2:** open. The labels' keys exist (6197baa), and a taken title or slug now ends on the friendly 500 page instead of a stack trace (fb0266c).
- **Why:** this is the core of a blog, and the navbar already offers it (`navbar.jspf:47-51`).
- **Builds on:**
  - `CategoryService.getAll` for the select;
  - `TagService.addPostTag`, which now looks tags up first;
  - `PostRepository.getByTitle` for the uniqueness check.
- **Size:** small to medium. Slug generation, validation with feedback, a role check (review A4) and the transaction for the tags (review C4).

**U4. Editing and deleting your own posts.**
- **Status after phase 4 part 1: done** (7008e81, b8e89fb): "Edit" for the author (the editor, prefilled, through `PostService.update`; the slug is kept) and "Delete" for the author and admins (a confirmation page, then `PostService.delete`). Unknown post: 404; someone else's: 403, checked on the stored post against the session user.
- **What:** "Edit" and "Delete" on a post page, shown only to its author and to admins.
- **Status after phase 2:** open; neither phase touched it.
- **Why:** authors need to fix mistakes.
- **Builds on:**
  - the editor from U3;
  - `PostService.update` and `delete`, both defective (`PostServiceImpl.java:182`; review D1, F3);
  - `TagRepository.removePostTag`.
- **Size:** medium. It depends on D1 and F3, plus an ownership check.

**U5. Comments.**
- **Status after phase 4 part 1: done except editing** (da2a687, aa863d1): back to the post after sending, errors on the post page with the text kept, a placeholder, a log-in link for anonymous readers (their POST is refused centrally), and deleting your own comment (an admin any).
- **What:**
  - more than one comment per user;
  - a delete button on your own comments;
  - after sending, return to the post;
  - editing is optional.
- **On develop:** the form exists under the post for logged-in users (`postDetail.jsp:47-66`) and `SendCommentAction` saves through `PostCommentService.save`.
- **Status after phase 2:** partly done. More than one comment per user works, because `pc_u_login` is no longer `UNIQUE` (`create.sql:96,99`, e28a6a4, review F2), and the form's labels exist (6197baa). Left: deleting your own comments, returning to the post, refusing anonymous requests in `SendCommentAction` (review A4), and editing.
- **Why:** comments are the main way readers take part, and the page already lists them.
- **Builds on:** `PostCommentService.delete` (works) and the comment list in `postDetail.jsp:68-101`.
- **Size:** small for what is left, once the login check is in (review A4). Editing is medium because of review D1.

**U6. Newest-first lists everywhere.**
- **What:** sort newest first on the category, tag and user lists as well.
- **On develop:** the "Feed" link worked and the home feed was newest first and published only.
- **Status after phase 2:** done in 20fdb02. The category and tag lists (`PostRepositoryImpl.java:104,92`) and another user's posts (`:69`) are sorted by publication date, newest first; your own posts, drafts included, by publication date or, for drafts, creation date (`:57`).
- **Why:** blog readers expect the newest posts first.
- **Size:** small (done).

**U7. Profile settings.**
- **What:**
  - a settings page to set name and surname and to change the password (asking for the current one);
  - the registration date shown on the profile.
- **Status after phase 2:** open. The navbar link no longer crashes: 60910d8 hid it in a JSP comment until this feature exists (`navbar.jspf:38-46`). The seeded accounts have names (e28a6a4), but a new account still cannot set one.
- **Status after phase 5 part 2: done** (3d2fbe5): see the capability table (2.2); the profile card shows the registration date. Email and login can be changed too, with the current password; `AccountCheck` keeps the session's login and the ownership checks right.
- **Why:** the profile card shows a name that nobody who signs up can set.
- **Builds on:**
  - the `blog.profsettings` key, kept for the hidden link;
  - `UserInfoService.update`, which works;
  - `UserService.update` and `changePassword`; `changePassword` hashes correctly since cf9aa7d (review A2), but both are still defective (review D1);
  - `ui_registeredAt`, already stored at registration (`UserServiceImpl.java:102`) but never displayed.
- **Size:** medium. A new action and page, the D1 fix and password checks.

**U8. Drafts and a publish step.**
- **What:**
  - list your drafts on My page, marked as drafts;
  - publish later;
  - hide unpublished posts from everyone else, including by direct link.
- **On develop:** the editor saves drafts (`SendPostAction.java:87-89`), `publishedAt` is set only on publishing (`PostServiceImpl.java:192-198`), and drafts are hidden from the feed, category and tag lists and from other users' post lists (review F4).
- **Status after phase 2:** open. Your own list is newest first with drafts placed by creation date (20fdb02), but drafts are still unmarked and readable by slug.
- **Status after phase 4: done.** The editor publishes a draft later (part 1); a draft is marked and dated by its creation in its author's list and on its page, and every action that shows it or acts on it answers 404 to anyone but its author and admins (`security.PostVisibility`; 4a545ec, faf79d1). Scheduled publishing (S8) is left for phase 5.
- **Status after phase 5 part 1:** S8 done too (546e94b).
- **Why:** authors rarely write a post in one sitting.
- **Builds on:** the `p_published`, `p_publishedAt`, `p_createdAt` and `p_updatedAt` columns (`create.sql:80-84`). Publishing later needs the `update` fix (U4).
- **Size:** small to medium now.

**U9. Roles that mean something, and an admin area.**
- **Status after phase 4 part 1: roles enforced, moderation by deletion done** (4d448c5, 26bfc0b, aa863d1, b8e89fb, 28c2c5e). Every action declares who may run it and the controller checks it; only writers and admins write posts; an admin deletes any post or comment from the post page. Left for phase 5: an admin area to promote users and manage categories and tags.
- **Status after phase 5 part 2: done** (e9c42da, 1749047, b1a523f, fb956a0, 10ae8be, d220661): the admin area lists users with role and post and comment counts, changes roles (safeguards: not one's own admin role, not the last admin), resets a password to a temporary one shown once (decision 4), deletes users without content, creates, renames and deletes categories, and renames, deletes and merges tags. Role changes and resets reach sessions on the next request (9ac6912).
- **What:**
  - only writers and admins can post;
  - an admin page to promote users to writer, delete any post or comment, and manage categories and tags.
- **Status after phase 2:** open. Since e28a6a4 the seed has an admin and four writers who can log in, so the roles can be tried out, but nothing checks them.
- **Why:** the schema defines the roles, but today they change nothing (2.3). A public site with registration needs at least the ability to delete spam.
- **Builds on:**
  - the role already loaded into `User` (`UserServiceImpl.java:143-150`);
  - the empty `AuthenticationFilter` as a place for the check (review A10);
  - the delete methods and the category and tag CRUD in 2.4.
- **Size:**
  - medium for the role check (review A4, D7);
  - medium again for an admin page with users, moderation, categories and tags.

**U10. Categories from the database, and a tag index.**
- **What:**
  - build the category links in the navbar and the editor's select from the `category` table instead of three hardcoded slugs (`navbar.jspf:7-24`, `postWrite.jsp:35-45`), each with its own message key;
  - add a page listing all tags.
- **Status after phase 2:** open.
- **Status after phase 5 part 2: done** (69ee5d8, 04e18a2): the navbar and the editor list the categories from the database (cached, invalidated by the admin's changes), translated by `blog.category.<slug>` where a key exists; one title per category otherwise (the judgement below, kept; review G4). **Phase 7 part 2** (b0023c9): per-language titles, the first option of the judgement below: `c_title_en` and `c_title_ru`, both required in the admin area, and no category keys in the bundles. The tag index (`action=tags`, navbar) lists the tags with visible posts and their numbers.
- **Why:** today a new category needs a code change and a new bundle key, and tags are only reachable from inside a post.
- **Builds on:** `CategoryService.getAll` (the service is instantiated on develop, but `getAll` is unused; since 845b994 `relatedPost` uses `getBySlug`) and `TagService.getAll`.
- **Judgement:** a localised navbar then needs per-language category titles. Add a `c_title_ru` column, or accept one title per category.
- **Size:** small without per-language titles; medium with them.

**U11. A complete "Comments" tab on user pages.**
- **What:** list each post once and add a real empty state.
- **On develop:** the post links work (review B3 fixed).
- **Status after phase 2:** partly done. The empty state exists (`userComment.jsp:4-6`, 845b994). Each post is still listed once per comment, which since e28a6a4 happens whenever a user comments twice on the same post (review F2).
- **Status after phase 4: done** (13434f5). Each post once with its author and the user's comments, dated with `format:date` and linked to `#comment-<id>` on the post page; drafts only for viewers who may open them; an empty state of its own. Checked in both languages.
- **Builds on:** `PostCommentRepository.getByUserLogin` (unused), plus one join to get post titles and slugs; or `DISTINCT` on the existing join (review F2).
- **Size:** small.

**U12. Finish the localisation.**
- **What:**
  - add the 13 missing keys (review B9);
  - move every hardcoded string in 3.8 into the bundles, including the messages set in Java;
  - translate `blog.userLogin` in `messages_ru`;
  - restore the language menu on the log-in and sign-up pages (removed entirely on develop);
  - set `<html lang>` from the session language.
- **On develop:** the form labels use `blog.email`, `blog.userLogin` and `blog.passwd`, and `blog.passwd` is translated.
- **Status after phase 2:** partly done. The 13 keys exist and `blog.userLogin` is translated (6197baa); the empty states, the 404 and 500 pages and the log-in and sign-up messages use message keys (845b994, 04bddb2, fb0266c, 4868ab0, f291ff4). Left: the strings still listed in 3.8, the language menu on the log-in and sign-up pages, and `<html lang>`.
- **Status after phase 4: done** (6297156, 18dc866, 37f518c, c2cbb85). See 3.8. `MessageBundlesTest` now fails on hardcoded text in the views.
- **Size:** small.

### 4.2 Essential blog features that are absent

**N1. Honest error, "not found" and empty states.**
- **What:**
  - a "Post not found" / "User not found" page with status 404;
  - a friendly 500 page;
  - separate messages for "no posts here yet" and "something went wrong";
  - links home from the log-in and sign-up pages;
  - a footer link that actually goes home.
- **Status after phase 2:** mostly done. One "Page not found" page with status 404 serves unknown actions and URLs (04bddb2) and missing posts, users, categories and tags (845b994); a friendly 500 page replaces the stack trace (fb0266c); an empty list says "No posts here yet." (845b994). Both pages link home. Left: links home from the log-in and sign-up pages, and the footer link (`base.tag:24`).
- **Why:** on develop an ordinary empty category was reported as an error, and a mistyped link or an unknown user showed a stack trace.
- **Builds on:** the catch-all fix in review B1/B6/B10 and the fragments `post.jspf` and `userDetail.jspf`.
- **Size:** small (now only the two links).

**N2. Readable post text and dates.**
- **What:**
  - keep paragraphs: a `white-space: pre-line` rule, or split the text into `<p>` elements;
  - format dates for the reader's language with `fmt:formatDate`.
- **Status after phase 2:** open. Since 5cec53c and de8d0db timestamps are stored as UTC and shown in the server JVM's time zone, but they are still printed raw.
- **Status after phase 4: done** (b747c29, 90bcdbe, 43db0e5). `blog:paragraphs` splits post bodies, excerpts and comments into escaped `<p>` elements with `<br>` for single line breaks; `format:date` formats every date with `fmt:formatDate` for the session's language, in UTC, with the zone named. See 3.9.
- **Why:** multi-paragraph posts currently run together (3.9), and dates show a trailing `.0`.
- **Builds on:** `postDetail.jsp:25-27`, `post.jspf:20,49` and the session locale already set in `fragment/base.jspf:8`.
- **Size:** small.

**N3. Pagination.**
- **What:** show N posts per page, with "older" and "newer" links, on the feed, category, tag and user lists.
- **Status after phase 2:** open. Since 20fdb02 every list is newest first, which pagination needs; the N+1 queries remain (review G1).
- **Why:** every list loads every post, at a cost of 1 + 3N queries (review G1).
- **Builds on:** the raw-SQL list queries in `PostRepositoryImpl`. The criteria API has no LIMIT (review D4), so this goes in raw SQL; the criteria-based feed query (`getLatestPost`) would move to raw SQL too.
- **Size:** medium. Four list queries, a count query and page links.
- **Status after phase 5 part 1: done** (8424e22). Ten posts a page (`dto.Page.SIZE`, a constant) on the feed, category, tag, user-post and search lists, with "Newer posts"/"Older posts" links that keep the other parameters (`blog:pageUrl`) and "Page n of m"; page 1 has no number in its address; a page past the last, 0, negative or not a number is 404. Each page costs three queries whatever its size: a count, one join of post, user and category, and one `IN` query for the tags (review G1).

**N4. Search.**
- **What:** a search box in the navbar; results by title and text.
- **Status after phase 2:** open.
- **Why:** readers cannot find an older post today.
- **Builds on:** `main.jsp` and `post.jspf` can show the results unchanged; the query is new raw SQL.
- **Size:** small with `LIKE`, which is fine at this scale. Medium with MySQL `FULLTEXT` and ranking.
- **Status after phase 5 part 1: done** (4022361) with `LIKE`: `action=search&q=…` (GET, anyone), title or body, ignoring case through the collation, the text escaped for `LIKE` and trimmed and cut to 100 characters, only posts the reader may see, paginated, the text shown escaped above the results; an empty search shows a hint. No ranking: newest first.

**N5. A layout that works on phones.**
- **What:**
  - a viewport meta tag;
  - a fluid content width;
  - a navbar that collapses or wraps cleanly;
  - log-in and sign-up cards that fit narrow screens;
  - the remaining inline styles moved into CSS.
- **Status after phase 2:** open. Since 0ac36f1 the pages render in standards mode (review B4), which a responsive layout needs; nothing else changed.
- **Why:** most blog reading happens on phones. Today there is no mobile layout at all (3.6).
- **Size:** medium. Two stylesheets plus inline styles in four files.
- **Status after phase 5 part 3: done** (18d8d8d): viewport, fluid column, a "Menu" disclosure for the navbar below 48em, cards and forms that fit 360 px, tables and code blocks scrolling in their own box, no inline style (3.6). Observed in a headless Chromium at 360 and 1280 px: no page wider than the screen.

**N6. Accessibility basics.**
- **What:**
  - a `lang` attribute;
  - a language switch that works with the keyboard (a real link or button, or links that are always visible);
  - text contrast of at least 4.5:1;
  - underlined or otherwise distinguishable links;
  - one `<h1>` per page;
  - `nav` / `main` / `footer` landmarks;
  - correct form labels, including the editor's and the comment box.
- **Status after phase 2:** open; neither phase touched it.
- **Why:** these are cheap and help everyone (3.7).
- **Size:** small to medium.
- **Phase 7 part 2:** repeated controls (a comment's Delete, the post's Edit and Delete, the admin rows' buttons, selects and fields) have accessible names that say which item they act on (91031e3, review B13), and the two menus close on a click outside or Escape with a small optional script (e47b3fa; the pages work without it).
- **Status after phase 5 part 3: done** (e279e62, 18d8d8d, 73269a3): `lang` (phase 4), the `<details>` language menu, contrast of at least 4.5:1 computed for every colour pair, underlined links, one `<h1>`, landmarks and a skip link, labels, required marks and errors tied to their fields, localised page titles, visible focus (3.7). axe-core 4.14.1 (WCAG 2.0–2.2 A and AA plus best practices): nine rules failed before, 377 times across the 100 page views (color-contrast 92, landmark-one-main and region 100 each, link-in-text-block 42, scrollable-region-focusable 12, target-size 11, page-has-heading-one 8, label-title-only 8, empty-table-header 4); none after, also on the five refused forms checked. Not done: a screen-reader run by a person, and the post's own language (S9), which phase 8 part 4 added (e1e20ae).

**N7. Password reset.**
- **What:** "Forgot password?" sends a one-time link by email.
- **Status after phase 2:** open.
- **Why:** with open registration, members who forget their password are otherwise locked out for good.
- **Builds on:** `UserService.getByEmail` and `changePassword` (review A2 and B10 were fixed in phase 1; the D1 fix is still needed).
- **New pieces:**
  - a token table;
  - an email library and an SMTP account;
  - expiry handling.
- **Size:** large for this project, because of the email infrastructure.
- **Judgement:** until it exists, an admin action "reset password for user X" (medium; part of U9) is a reasonable stopgap.

## 5. Suggested features

These go beyond the essentials. Each is proportionate to a small framework-free project unless the table says otherwise.

| Id | Feature | Why it matters for a blog | Builds on | Size and reason |
|---|---|---|---|---|
| S1 | Markdown in posts (headings, links, code, emphasis) | Technical posts like the seed ones need code blocks and links | `postDetail.jsp:25-27`; one small library such as commonmark-java, with raw HTML disabled so output stays escaped | Small: render on display. Medium with a live preview in the editor |
| S2 | RSS/Atom feed | Many blog readers follow by feed; it is cheap | An action that forwards to a JSP producing XML, reusing the newest-first query (`PostService.getLatestPost`) | Small |
| S3 | Related posts under a post (same category or shared tags) **Done in phase 7 part 3** (28568b0) | Keeps readers on the site | `PostService.getCategoryPost` and `getTagPost` already exist | Small |
| S4 | Category and tag sidebar with post counts **Done in phase 7 part 3** (f2a6d7a) | Shows what the blog is about at a glance | `CategoryService.getAll`, `TagService.getAll`; one GROUP BY query | Small |
| S5 | Comment count and reading time on post cards **Done:** the count in phase 7 part 3 (2d74181), the reading time in phase 8 part 1 (8a38ddd) | Helps readers choose what to open | `post.jspf`; a count query (take care with N+1, review G1) | Small |
| S6 | Archive by month **Done in phase 7 part 3** (fe7847d) | Standard blog navigation for older posts | `p_publishedAt`; one GROUP BY query and a list page | Small to medium |
| S7 | Richer author pages: bio, registration date, post and comment counts, avatar **Done in phase 8 part 1** (b40b858, 9ed2a2a; initials avatars) | Multi-author blogs live on author identity | `userDetail.jspf`; `ui_registeredAt`; a new `ui_bio` column. Gravatar sends a hash of the email to a third party, so generated initials avatars are the private alternative | Small to medium |
| S8 | Scheduled publishing | Authors can queue posts | `p_publishedAt` plus a `p_publishedAt <= NOW()` filter; no scheduler needed once U8 exists | Small after U8 |
| S9 | Post language (RU/EN) and a feed filtered by the UI language **Done in phase 8 part 4** (e1e20ae, 0c99dad, 0738ca1: `p_lang` chosen in the editor, `lang` on the post's title and text, `og:locale`, and a filter "All · English · Русский" by `?lang=` on every reading list and the RSS feed, not by the interface language, so that a reader of both languages sees both by default) | The UI is bilingual and so is the content (3.8) | A new `p_lang` column, an editor select, and a filter in the list queries | Medium |
| S10 | Comment moderation queue (approve before showing) **Done in phase 8 part 3** (b04c766, fc7c422; new members only, decision 11: `pc_approved`, "has an approved comment" derived, an admin queue with Approve and Delete) | Protects an open site from spam | `post_comment` plus a new `pc_approved` column; the admin area (U9) | Medium |
| S11 | Pinned or featured posts **Done in phase 7 part 3** (73bc234) | Keeps an introduction or an important post on top | A new `p_pinned` column and an ORDER BY | Small |
| S12 | Copy-link and share links; `<meta name="description">` and Open Graph tags **Done in phase 8 part 1** (7e9979b, 636b587; the address shown as text instead of a copy button) | Posts get shared; links look better in messengers | `base.tag` head; the post excerpt | Small |
| S13 | sitemap.xml and readable URLs (`/blog/post/<slug>`) **Done in phase 8 part 2** (92e8239..ed56eb8: a router servlet, links from `routing.Routes`, 301 from the old addresses, `sitemap.xml`, `robots.txt`) | Search engines; memorable links | Slugs from U3; a second servlet mapping or a rewrite rule | Small (sitemap) to medium (URLs, because every link is built as `controller?action=...`) |
| S14 | Likes or bookmarks **Done in phase 8 part 4: both** (a6ac706, be6ec26: `post_like` and `bookmark` keyed by member and post, toggle buttons, counts on cards in one `IN` query, a private "Saved" list) | Lightweight reader feedback; "read later" | A new table keyed by user and post | Medium |
| S15 | "Become a writer" request that an admin approves **Done in phase 8 part 3** (c23a764, fcdf403: a `writer_request` table, one waiting request per member, approve through the role change, decline with a reason) | A path from reader to author that uses the existing roles | U9; a small request table | Medium |
| S16 | Images in posts (upload) | Design posts (one seed category) need images | Servlet 3 multipart; storage outside the WAR; serving and validation | Large |
| S17 | Email notifications (reply to your post, new comment) | Brings people back | The same SMTP setup as N7 | Large |
| S18 | About page and a footer with contact and licence **Done in phase 7 part 3** (c907ada); the licence in phase 8 part 1 (c775f8e: posts CC BY 4.0, code MIT), extended to comments in phase 8 part 3 (c85c41f) | Readers want to know whose blog this is | `base.tag:22-26` (the footer only says "Blog") | Small |

**Phase 8** (from 2026-12-07) does the rest the owner asked for: part 1 did S5's reading time, S7 and S12 (and the licence of S18); part 2 did S13; part 3 did S10 and S15 (with comments under CC BY 4.0 and a copy-link button); part 4 did S9 and S14 (likes and bookmarks both), which closed the phase. S16, S17 and N7 are not built (the owner's decision of 2026-12-07: no infrastructure features). **Phase 7 part 3** (2026-11-30) did S3, S4, S5 (the comment count), S6, S11 and S18, the "reading extras" the owner chose; S7, S9, S10 and S12–S17 were not chosen and are not planned (`doc/plan.md`, phase 7). None of S1–S18 was started in phases 1 and 2. **Phase 5 part 1** did S1 (7b76ba7: commonmark-java 0.21.0, raw HTML escaped, no live preview), S2 (c08eea2: RSS 2.0, not Atom) and S8 (546e94b).

**Not proportionate here** (they make sense only at scale or with a team):
- a separate search server such as Elasticsearch;
- caching layers or a CDN;
- social or OAuth log-in;
- real-time notifications over WebSockets;
- analytics dashboards;
- multiple blogs on one install;
- a REST API with a single-page front end.

A MySQL `LIKE` or `FULLTEXT` query, server-rendered pages and a session log-in are enough for this project.

## 6. Priorities

**Prerequisite (technical, not features): review stage 1.** It covers the seed script (including the admin's `user_info` row), password hashing, the sign-up parameter mismatch (review B8), catch-all error handling, the missing message keys (review B9) and request encoding. None of the features below could be used or tested until this was done. **Done in phase 1** (e28a6a4..52b1bc8); phase 2 (503a917..2b11202) then made persistence robust, which no feature below needs to wait for any more.

**Tier 1: a minimally complete blog.** Readers can read and comment; writers can publish and correct.
1. U1 log in (log-out exists on develop), and U2 working, honest registration (including renaming "Sign in"). **Done in phase 1**, except the return-to-page redirect (U1) and the password confirmation (U2).
2. U6 newest-first lists (the feed is done on develop), and N1 honest error, empty and not-found states. This also removes the crashing navbar link: hide "Profile settings" until U7 exists. **Done in phase 1** (U6: 20fdb02; N1: 04bddb2, fb0266c, 845b994; the link: 60910d8), except N1's links home from the log-in and sign-up pages and the footer link.
3. U3 writing posts (saving works on develop; slugs, checks and feedback remain), with the U9 role check so that only writers and admins can publish. Open.
4. U5 comments beyond one per user, with deleting your own comments. **Comments beyond one per user done** (e28a6a4); deleting your own is open.
5. U4 editing and deleting your own posts, and admin deletion of any post or comment (the moderation part of U9). Open.
6. N2 paragraphs and readable dates. Open.
7. U11 the user's comments tab, and U12 the localisation clean-up. **Partly done:** U11's empty state (845b994); U12's missing keys and the Russian `blog.userLogin` (6197baa).

**Tier 1 is done after phase 4 (2026-11-25):** U3, U4, U5 (deleting comments; editing them has no screen) and the U9 role check and moderation in part 1; N2, U11, U12, the return-to-page redirect of U1 for the comment link, and the remaining N1 links (log-in and sign-up pages, footer) in part 2. U2's password confirmation is still open.

**Tier 2: what comes next.** None of these was started in phases 1 and 2. Phase 4 did U8 (drafts, publishing later, hidden from direct links), so S8 is what is left of it.
- U8 drafts and publishing (saving drafts works on develop), then S8 scheduled publishing almost for free. **S8 done in phase 5 part 1.**
- U7 profile settings. **Done in phase 5 part 2.**
- N3 pagination (needed once there are a few dozen posts) and N4 search. **Done in phase 5 part 1.**
- U10 categories from the database and a tag index, and the rest of the U9 admin area (roles, categories, tags). **Done in phase 5 part 2**, with U2's password confirmation.
- N5 phone layout and N6 accessibility. **Done in phase 5 part 3**, with the self-hosted font (plan decision 6). Tier 2 is complete.
- S2 RSS and S1 Markdown. **Done in phase 5 part 1**, with S8 scheduled publishing.
- N7 password reset, or the admin reset stopgap first. **The admin reset is done in phase 5 part 2** (b1a523f); reset by email stays out of scope (decision 4).

**Tier 3: optional.** None was started in phases 1 and 2. In rough order of value for effort:
- S3 related posts;
- S5 counts on cards;
- S4 sidebar;
- S18 about page;
- S12 sharing and meta tags;
- S11 pinned posts;
- S6 archive;
- S7 author pages;
- S9 post language (done in phase 8 part 4);
- S10 moderation queue (done in phase 8 part 3);
- S13 sitemap and readable URLs (done in phase 8 part 2);
- S15 writer requests (done in phase 8 part 3);
- S14 likes (done in phase 8 part 4, with bookmarks);
- S16 images;
- S17 notifications.

## 7. Corrections to `doc/arch.md` and `doc/review.md` (applied)

This section listed four corrections. All were applied during the reconciliation with develop on 2026-11-16:
1. The admin's missing `user_info` row as a second reason it cannot log in: added to review A2, D2 and the stage-1 roadmap.
2. Review F4's "no ordering": F4 was rewritten for develop and records that the category and tag lists were already ordered, oldest first.
3. Review B7's incomplete list of hardcoded strings: B7 now gives the complete develop list (the same as 3.8 here).
4. `doc/arch.md` §3 Views: the exceptions to "every link is `<c:url value=''>` plus `action`" were added.

The items this section had confirmed (review A1, A3, A4, B1, B3, B6, F1, F2 and F3, and the arch.md "Unfinished features" list) were re-checked against develop; their new status is recorded in each finding.

## 8. Not verified

- **What was run.** This review ran nothing; Maven, Tomcat and MySQL were not installed when it was written, and the bundled JDK (Temurin 25.0.4.1 inside the VS Code Java extension, not on `PATH`) was used only to compile the sources into a scratch directory. The phase 0 work then ran the app through the Maven wrapper and Cargo, and phases 1 and 2 ran it again (Tomcat 9.0.123 via Cargo, MySQL 8.4.13 by hand and in Docker Compose): the seed script, the main pages, the log-in of all six seeded accounts, the profile of a user with no `user_info` row and of the admin, a Cyrillic sign-up, time zones, a database that is stopped, paused or down at startup, and redeploys. These runs are recorded in the commit messages and in `doc/review.md`. Sections 2 and 3 mark what those runs confirmed. The update for phases 1 and 2 was itself made by reading the code and the commit messages, not by running the app. Everything still marked **Inferred** comes from reading the code: appearance, phone rendering, hover and keyboard behaviour, the footer link and collapsed paragraphs.
- **Phase 4 part 2** ran every page in English and Russian through a scripted HTTP client (recorded in `doc/plan.md`, phase 4): it checked the HTML (`<html lang>`, message keys, dates, escaping, text of the other language), not how pages look in a browser; the hover-only language menu on the log-in and sign-up cards and the paragraph spacing were not seen rendered.
- **Quirks mode** (review B4) was fixed in 0ac36f1, so layout statements now hold for the mode the pages render in; the rendered layout itself was not checked.
- **Contrast ratios** were computed from the CSS colour values; they were not measured on rendered pages. **Phase 5 part 3:** the new ones were computed the same way and axe-core checked them on the rendered pages in Chromium.
- **Google Fonts.** Whether the fonts load (offline, or blocked for privacy) was not checked. **Phase 5 part 3:** moot; the font is served by the application, and the browser's network log of the 100 page views had no request outside localhost.
- **Browsers (phase 5 part 3).** Only Chromium (Playwright 1.65.1) rendered the pages. Firefox and Safari were not tried; the navbar's collapse needs `:has()` (Firefox 121, Safari 15.4), and without it the menu's items are simply always shown. No screen reader was used. **Phase 6 part 2:** Firefox 159 and WebKit 27.2 (Playwright's builds, on Linux) rendered every page too (3.7). Still not tried: Safari itself on macOS or iOS, browsers without `:has()`, and any screen reader.
- **Russian labels on Java 8.** They render correctly on JDK 25 (observed). Since 6197baa the bundle is ASCII-escaped and `MessageBundlesTest` checks that it decodes as ISO-8859-1, the way Java 8 reads it; a Java 8 JVM itself was not tried.
- **Sizes are estimates.** They assume the review fixes they name are done first.
