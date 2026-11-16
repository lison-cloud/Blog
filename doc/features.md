# Functionality review: Blog (`by.bsuir:blog`)

*Originally written against `main` (aec5da2) on 2026-11-16 by a Claude Code review agent, by reading the code (actions, services, repositories, JSPs, CSS, message bundles and `create.sql`), and reconciled with `develop` (28e5c76) the same day. It describes the develop code. This review did not run the app; later that day the phase 0 work ran it (Tomcat 9.0.123 via Cargo, JDK 25.0.4.1, MySQL 8.4.13, Connector/J 8.0.16), and statements it confirmed are marked **Observed (2026-11-16)**.*

This document looks at the application as a product: what visitors and members can do today, what the UI is like, and what features are missing or worth adding. It complements `doc/arch.md` (how the code is built) and `doc/review.md` (technical defects and a technical roadmap). Technical findings are not repeated here. They are referenced by their ids in `doc/review.md`, for example "review A2".

**Path conventions.**
- Java files are relative to `src/main/java/by/bsuir/blog/`.
- `pages/`, `fragment/` and `tags/` mean `src/main/webapp/WEB-INF/pages/`, `.../fragment/` and `.../tags/template/`.
- `css/` means `src/main/webapp/css/`, and `web.xml` means `src/main/webapp/WEB-INF/web.xml`.
- `messages_en` and `messages_ru` mean `src/main/resources/Blog-messages_en.properties` and `..._ru.properties`. `create.sql` is in `src/main/resources/`.

**How to read the statements.**
- A plain statement with a `path:line` citation was checked in the code.
- **Inferred:** behaviour or appearance deduced from the code plus standard browser, servlet or Java behaviour, and not observed.
- **Observed (2026-11-16):** seen in the phase 0 run.
- **Judgement:** product opinion.
- **On develop:** says what develop changed compared with main, where that matters.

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

**Current state.** The app is a multi-author reading site whose write side has been started on develop but cannot be reached through the UI.
- **Reading works.** A visitor can list published posts newest first, filter them by category or tag, read a post with its comments, and open an author's page with that author's posts and comments.
- **Writing exists but is locked away.**
  - Develop added a post editor that really saves posts (as drafts or published), a comment form and a log-out.
  - But nobody can get a session: the sign-up form always fails with "Invalid data" (review B8), and log-in fails for every account (review A2).
  - With a session obtained by a hand-made sign-up request, a user can publish (after typing a unique slug by hand, review F6) and comment once in the whole system (review F2).
  - Nothing on screen can edit a profile, edit or delete content, or use the admin and writer roles.
- **A fresh install has nothing to read.** The seed script stops before the posts (review F1), so the home page shows "Some error happened. No posts...".

The service layer is still further along than the UI. Comment deletion, category and tag CRUD, and post deletion exist without any screen, and several of those methods fail when called (review D1, F3).

**UI.**
- **Judgement:** the templated pages share one simple, coherent reading layout: dark header, sticky navbar, a single column of white cards, and a footer.
- The weak points are these:
  - feedback: one "Some error happened" message covers both errors and empty results, and the new forms show no error at all;
  - labels: every label in the new editor and comment form, and the log-out link, show `???blog.…???` because 13 message keys are missing (review B9);
  - dead ends: the "Profile settings" link crashes, several user pages crash for unknown users, and the log-in and sign-up pages have no way back;
  - text that is hardcoded or not translated;
  - no mobile layout at all;
  - several basic accessibility problems.

**Top missing features:**
- sign-up and log-in that work;
- writing posts without typing a slug, with feedback on errors;
- comments beyond one per user;
- editing and deleting your own content;
- pagination;
- publishing a draft later;
- an admin role that can actually moderate;
- error and empty states that tell the truth.

Section 6 gives the order.

## 2. Current functionality by visitor type

### 2.0 What a fresh install contains

- `create.sql` creates the three roles (`create.sql:89-91`), one user `admin` (`:102-103`) and three categories (`:112-114`). It then stops at the first post insert (`:118`), as review F1 explains. So there are no posts, comments or tags.
- The only account cannot log in, for two independent reasons:
  - its password is stored in plain text (review A2);
  - it has no `user_info` row. Its `u_ui_id` is NULL (`create.sql:22,102`), and `authenticate` fails on that too (review A2, D2).
- No new account can be created through the sign-up form (review B8).
- **Observed (2026-11-16):** after `create.sql` (run with `--force`), the database holds 3 roles, the admin, 3 categories, 22 tags, and no posts, comments or post-tag links; the home page is HTTP 200 with "Some error happened. No posts...". Every category link shows the same text. On develop no action through the UI succeeds in writing anything.

The tables below describe what the code does once the database holds valid data. On a fresh install most "Working" rows have nothing to show.

### 2.1 Anonymous visitor

| Capability | Status | Evidence | Notes |
|---|---|---|---|
| List all posts (home page) | Working | `DefaultAction.java:41-51`, `PostServiceImpl.java:84-99`, `PostRepositoryImpl.java:120-133`, `pages/main.jsp` | **On develop:** published posts only, newest first. Reached through the header logo (`fragment/header.jspf:3`), `/blog` or "Feed". No pagination. |
| "Feed" link in the navbar | Working | `fragment/navbar.jspf:4-6` links to `latestPost`, registered at `ActionFactoryImpl.java:34` | **On develop:** fixed; it shows the same list as the home page (observed: HTTP 200). |
| Browse a category | Working | `navbar.jspf:7-24` (three fixed slugs), `fragment/post.jspf:39-44`, `RelatedPostAction.java:50-51`, `PostRepositoryImpl.java:97-107` | Published posts only, oldest first (`:102`). An empty category shows the error text (review B6). |
| Browse a tag | Working, but only from the tag links on a post | `fragment/tag.jspf:7-16`, `RelatedPostAction.java:48-49`, `PostRepositoryImpl.java:85-95` | No page lists the tags. Published only, oldest first (`:90`). |
| Read a post | Working for a known slug | `PostDetailAction.java:42-61`, `pages/postDetail.jsp` | **On develop:** an unknown slug shows the generic error page instead of HTTP 500 (observed: HTTP 200 with the no-posts text). A draft can be read by anyone who knows its slug (review F4). See 3.9 for how the text is shown. |
| Read comments | Working (read only for visitors) | `postDetail.jsp:75-108`, `PostServiceImpl.java:171-172` | Anonymous visitors see `???blog.cantwritecomment???` above the comments (review B9). |
| View an author's profile | Partly working | `UserProfileAction.java:42-61`, `pages/userProfile.jsp:1-2`, `fragment/userDetail.jspf:1-24` | The card shows name and surname, `@login` and three tabs, and nothing else. Nothing ever sets name or surname (see U7), so for registered users the name line is blank. **On develop:** an unknown login, the admin (no `user_info` row, review D2; observed) and a commenter who is not a registered user (the seed author `Andrey2008`, `create.sql:145`) now give HTTP 500 instead of an empty card (review B10). |
| View an author's posts | Working | `UserPostAction.java:50-79`, `pages/userPost.jsp` | **On develop:** visitors see only published posts (`PostRepositoryImpl.java:62-72`). No order (`:55,66-67`). |
| View an author's comments | Partly working | `UserCommentAction.java:49-70`, `pages/userComment.jsp:4-45` | **On develop:** the post links work (review B3 fixed; observed). A post is listed once per comment (review F2), and a user with no comments gets no message (3.4). |
| Switch language (EN/RU) | Partly working | `fragment/language.jspf:1-14`, `filter/LocaleFilter.java:33-55` | Hover-only menu on templated pages. **On develop:** the commented-out menu was removed from the log-in and sign-up pages, so it is entirely absent there. Many strings are not translated (3.8). |
| Register ("Sign in") | In UI, broken | `pages/signin.jsp:24-39`, `SignInAction.java:44-80`, `UserServiceImpl.java:84-104` | **On develop:** the form sends `login`, but the action reads `userLogin`, so every submission shows "Invalid data" (review B8). A hand-made request that sends `userLogin` registers the account and logs it in. A taken email or login is now reported ("user with that email\|login exists") and no longer logs you in (review A1). The stored password is still unusable (review A2). All of this was observed on 2026-11-16. |
| Log in | In UI, broken | `pages/login.jsp`, `LoginAction.java:43-74` | Fails for every account (review A2). **On develop:** a registered user with the right password gets "Wrong password or login"; the admin and an unknown email give HTTP 500 (review A2, B10). All observed on 2026-11-16. With a real bcrypt hash written into the database by hand, log-in worked. |
| Search, archive, RSS, pagination, about page | Absent | No action for them in `ActionFactoryImpl.java:32-47`, and no page or query | |

### 2.2 Logged-in user

On develop there is no way to become logged in through the UI (2.1). The only way is a hand-made sign-up request that sends the `userLogin` parameter (review B8, A3). The rows below describe what such a session can do.

| Capability | Status | Evidence | Notes |
|---|---|---|---|
| See that you are logged in | Working | `navbar.jspf:25-49` | The navbar shows your login, a log-out link, "Profile settings" and "Write Post" instead of "Log in" / "Sign in". The login is printed unescaped (review A3). The log-out label renders as `???blog.logout???` (review B9). |
| My page | Partly working | `UserHomeAction.java:42-61`, `pages/userHome.jsp:1-2` | The same card as the public profile, with nothing personal on it: no settings, no drafts list, no email. |
| Write a post | Partly working | `pages/postWrite.jsp`, `SendPostAction.java:52-106`, `PostServiceImpl.java:192-210` | **On develop:** saves the post with title, body, category (three fixed slugs), space-separated tags and a draft/publish choice, then redirects to the home page (observed: a published post with two new tags was saved and linked). Gaps: the slug must be typed by hand and be unique, and a duplicate title or slug gives HTTP 500 (review F6); errors are never shown (review B11); every label shows `???blog.…???` and the body starts as `???blog.text???...` (review B9); any logged-in user can publish (review A4); the post and its tags are not saved atomically, and failing tags are dropped silently (review C4). |
| Edit or delete your own post | Backend only (defective) | `PostServiceImpl.java:179-220` | `update` inserts a new row (`:186`). `delete` fails for any post with comments or tags (review F3). |
| Comment on a post | Partly working (once per user) | `postDetail.jsp:55-74`, `SendCommentAction.java:39-66`, `PostCommentServiceImpl.java:99-123` | **On develop:** the form under the post saves the comment and redirects to the home page. Because `pc_u_login` is `UNIQUE` (`create.sql:63`), each user's second comment anywhere gives HTTP 500 (review F2; observed). The text box starts with "..." and the button label is `???blog.send???` (review B9, B11). |
| Edit or delete your own comment | Backend only (edit defective) | `PostCommentServiceImpl.java:125-147` | `update` fails (review D1); `delete` works. |
| Profile settings (name, surname, password) | In UI, broken; backend defective | `navbar.jspf:38-43` links to the unregistered `changeSettings` (HTTP 500); `UserServiceImpl.java:193-204,231-239` | `update` and `changePassword` always fail (review D1). |
| Log out | Working | `LogoutAction.java:28-35`, `navbar.jspf:32-37` | **On develop:** new. It invalidates the session and redirects home (observed). It is a GET link (review A5), labelled `???blog.logout???`. |
| Delete your account | Backend only (defective) | `UserServiceImpl.java:206-216` | Fails for a user who has posts (review F3). |
| Drafts, publish later | Partly working | `postWrite.jsp:22-32`, `SendPostAction.java:90-92`, `PostServiceImpl.java:196-202`, `UserPostAction.java:66-69` | **On develop:** the editor saves a post as a draft (`p_published = 0`, no `p_publishedAt`). Drafts are hidden from the feed, category and tag lists and from other users' post lists, and shown in their author's "Posts" tab with no draft marker and a blank date. There is no way to publish a draft later (`update` is defective), and anyone with the slug can read it (review F4). |

### 2.3 The roles in the schema: `user`, `writer`, `admin`

- **What exists.** The `user_role` table defines `admin`, `writer` and `user` (`create.sql:89-91`). The code duplicates them in a hardcoded map (`UserRoleRepositoryImpl.java:15-21`, review D7).
- **`user`.** Every registration gets this role (`UserServiceImpl.java:97`). No screen changes a user's role. The only code that could, `UserService.update`, is defective (review D1).
- **`writer`.** There is no writer account, no way to become one, and no capability attached to the role.
  - **Judgement:** the name suggests "may publish posts".
- **`admin`.** One seeded account exists, and it cannot log in (2.0). There is no admin page, action or link.
- **Roles are never checked.** The role is loaded into the `User` object (`UserServiceImpl.java:135-142`). Apart from `UserServiceImpl.java:97`, which sets it, no action or JSP reads `userRole`. `AuthenticationFilter` (develop) is empty and not declared (review A10).
- **Result.** Every logged-in user has the same capabilities. "Write Post" is shown to all of them (`navbar.jspf:44-48`), and on develop any of them can publish (review A4). The editor page opens even without logging in, but submitting it then just redirects home without saving (observed).
- **Judgement:** keep the three-role model and make it real. It fits a small multi-author blog:
  - an admin manages users, categories and moderation;
  - writers publish;
  - users comment.

### 2.4 Backend capabilities that no screen uses

This table matters for effort estimates. "Works as written" means the method would do its job if an action called it today. Rows marked **Used on develop** are now called by a screen and are kept for reference.

| Method | Works as written? | What a screen would still need |
|---|---|---|
| `PostService.save` (`PostServiceImpl.java:192-210`) | **Used on develop** by `sendPost`. Yes: `createdAt` is now set (review F3). Not atomic with its tags (review C4) | Slug generation and uniqueness checks (review F6) |
| `PostService.update` (`:179-190`) | No. It inserts a new row (`:186`) | Call `repository.update`; the D1 fix |
| `PostService.delete` (`:212-220`) | Only for posts without comments or tags (review F3) | Cascades or ordered deletes |
| `PostService.getAll` (`:67-82`) | Yes, but unordered and including drafts. **Unused on develop**: the feed uses `getLatestPost` | Nothing; delete it or use it for an admin list |
| `PostRepository.getLatestPost` (`PostRepositoryImpl.java:120-133`) | **Used on develop** by the feed: published only, newest first (it replaced `getAllOrderByPublishedDate`) | — |
| `PostRepository.getByTitle` (`:37-49`) | Yes | Useful for "title already taken" (`p_title` is UNIQUE, `create.sql:45`) |
| `PostCommentService.save` (`PostCommentServiceImpl.java:89-113`) | **Used on develop** by `sendComment`. Yes, for each user's first comment (review F2) | A trustworthy author (review A3–A5) and the F2 fix |
| `PostCommentService.update` (`:125-137`) | No (review D1) | The D1 fix |
| `PostCommentService.delete` (`:139-147`) | Yes | An ownership or admin check |
| `PostCommentRepository.getByUserLogin` (`PostCommentRepositoryImpl.java:37-48`) | Yes | A simpler basis for the user's comments page (U11) |
| `TagService.getAll` (`TagServiceImpl.java:39-46`) | Yes | A tag index page |
| `TagService.addPostTag` (`:88-108`) | **Used on develop** by `PostService.save`. It now looks a tag up before creating it (review F2), but it is not atomic (review C4) and swallows every error | Report failures |
| `TagService.save` / `update` / `delete` (`:58-86`) | `save` and `update` yes; `delete` fails while any post uses the tag (`create.sql:80-82`) | Admin screens |
| `TagRepository.removePostTag` (`TagRepositoryImpl.java:80-88`) | Yes | The post editor |
| `CategoryService`, six methods (`CategoryServiceImpl.java:37-94`) | Yes, except `delete` while posts use the category (`create.sql:55-57`). **On develop** the service is instantiated and `getBySlug` is used by `sendPost`; the other five are unused | Admin screens; a dynamic navbar and editor select (U10) |
| `UserService.getByEmail` (`UserServiceImpl.java:218-229`) | Yes for a known email. An unknown email throws `UserServiceException` (`:224`) instead of returning empty (review B10) | Return an empty `Optional` |
| `UserService.update` / `changePassword` (`:193-204`, `:231-239`) | No (review D1). `changePassword` would also store a salt (review A2) | The D1 and A2 fixes |
| `UserService.delete` (`:206-216`) | Only for users without posts (review F3) | A decision on what happens to their posts |
| `UserInfoService.update` (`UserInfoServiceImpl.java:58-66`) | Yes, if the object was loaded first | A settings form |

## 3. The application as written (UI review)

Layout and appearance are read from the JSPs and CSS, and are marked **Inferred** where they go beyond what the code states. The phase 0 run checked responses and HTML, not visual rendering, so what it confirmed is marked **Observed**. One caveat applies to all of section 3: every page renders in quirks mode (review B4, observed: the `<link>` tags precede the doctype), which can change sizing compared with what the CSS suggests.

### 3.1 Pages and layout

**Shared layout.** Templated pages use `tags/base.tag:13-27`:
- a dark header bar with the "Blog" title and the language menu (`fragment/header.jspf`, `css/main.css:33-67`);
- a white navbar that sticks to the top when scrolling (`main.css:87-93`);
- a content column with 20% margins on each side (`main.css:54-56`);
- a dark footer 100px high that repeats the "Blog" title (`main.css:210-220`).

**Inferred:** a centred single column about 60% of the window wide, with grey page background and white cards. Fonts are Georgia for body text and Roboto Slab from Google Fonts for the header and navbar (`fragment/style.html:1-3`, `main.css:29,35,96`).

| Page | Reached by | Shows |
|---|---|---|
| `main.jsp` (feed, category, tag) | Logo, "Feed", category links, tag links | Post cards (`post.jspf:6-62`): author link, raw timestamp, title, tags, the category as a bordered box a quarter of the card wide (`main.css:180-188`), a 400-character excerpt (`post.jspf:49`) and a "More" button. |
| `postDetail.jsp` | Card title or "More" | Author, timestamp, title, full text, tags, a category label and plain link, then (develop) a comment form for logged-in users, "Comments:N" and the list of comments. No previous/next or related posts. |
| `userProfile.jsp`, `userHome.jsp` | Author links; your own login in the navbar | Both pages are identical: only the user card (`userDetail.jspf`). |
| `userPost.jsp` | "Posts" tab | The user card plus the post list (drafts included for their author). |
| `userComment.jsp` | "Comments" tab | The user card plus one box per comment, headed by the post title. The box is styled inline (`userComment.jsp:12`). |
| `postWrite.jsp` | "Write Post" | **On develop:** draft/publish select, category select, slug, title, a text area 500px high, a tags field and a "Save" button. The fields are styled in `main.css:243-277` (the comment form in `:278-291`); the form's rows are still styled inline (`postWrite.jsp:3,21,34,50-63`). |
| `login.jsp`, `signin.jsp` | "Log in", "Sign in" | A standalone centred card (`css/login.css:24-34`). No header, navbar or footer. |

No error page, "not found" page, settings page, admin page, search results or about page exists.

### 3.2 Navigation map

```mermaid
flowchart TD
    NAV["Header and navbar<br/>(every page except log-in and sign-up)"]
    LIST["Post list: main.jsp<br/>feed, category, tag"]
    POST["Post page: postDetail.jsp<br/>with comment form when logged in"]
    USER["User pages: card and tabs<br/>userProfile, userHome, userPost, userComment"]
    WRITE["Editor: postWrite.jsp"]
    LOGIN["Log in: login.jsp<br/>no header, no link home"]
    SIGNUP["Sign in = register: signin.jsp<br/>no header, no links"]
    ERR["HTTP 500 with stack trace"]
    EMPTY["Page saying: Some error happened. No posts..."]

    NAV -->|"logo, Feed"| LIST
    NAV -->|"Development, Administration, Design"| LIST
    NAV -->|"Log in (anonymous)"| LOGIN
    NAV -->|"Sign in (anonymous)"| SIGNUP
    NAV -->|"own login (logged in)"| USER
    NAV -->|"Write Post (logged in)"| WRITE
    NAV -.->|"Profile settings (logged in)"| ERR
    NAV -->|"log-out link (logged in)"| LIST
    LIST -->|"title, More"| POST
    LIST -->|"author"| USER
    LIST -->|"tag, category"| LIST
    POST -->|"author, commenter"| USER
    POST -.->|"commenter who is not a user"| ERR
    POST -->|"tag, category"| LIST
    POST -->|"Send comment: first one per user"| LIST
    POST -.->|"Send comment: any later one"| ERR
    USER -->|"Profile, Posts, Comments tabs"| USER
    USER -->|"post title on Posts or Comments tab"| POST
    WRITE -->|"Save: new title and slug"| LIST
    WRITE -.->|"Save: duplicate title or slug"| ERR
    LOGIN -->|"Create an Account"| SIGNUP
    LOGIN -.->|"submit: no account can log in"| LOGIN
    LOGIN -.->|"submit: unknown email"| ERR
    SIGNUP -.->|"submit: always Invalid data"| SIGNUP
```

Dotted arrows are links or form submissions that end in an error or a misleading page. A post or user that cannot be found leads to `EMPTY` or `ERR` (3.4).

**Dead or misleading UI.**
- **A navbar link that crashes.** "Profile settings" links to `changeSettings` (`navbar.jspf:38-43`), which is not registered: HTTP 500 (review B1). **On develop** "Feed" works.
- **Labels that show raw keys.** The log-out link, every editor label, the comment button, "no comments" and the category label on the post page show `???blog.…???` (review B9).
- **The footer link does not go home.** It is `<c:url value='' />` (`base.tag:25`), which produces `href=""`.
  - **Inferred:** clicking it reloads the current page.
- **The stylesheet `css/style.css` does not exist.** `base.tag:10-11` links it on every templated page.
  - **Observed (2026-11-16):** the request is a 404. **Inferred:** no visible effect, because `main.css` comes from the prelude (`web.xml:19`).
- **The editor's author link is empty.** `postWrite.jsp:6-11` now prints your login, but the link carries `${post.userLogin}`, which `WritePostAction` never sets, so it leads to the generic error page. The hardcoded time "Today 15:34" is still in the page, but inside an HTML comment (`postWrite.jsp:13-15`): the phase 0 run found it in the HTML, and a browser does not display it.
- **After saving, you land on the home page.** Both the editor and the comment form redirect to `/blog` (`SendPostAction.java:105`, `SendCommentAction.java:65`) rather than to the post.
- **"No tags>".** A stray `>` in `tag.jspf:3` prints that text on every untagged post (observed as "No tags >").
- **"Log in" next to "Sign in".** `messages_en:10-11` uses "Sign in" for registration, and the navbar puts the two links side by side.
  - **Judgement:** in English UIs "sign in" means log in, so this will confuse people. Use "Sign up" or "Register". The Russian labels ("Войти" / "Регистрация") are already clear.
- **"Administration" is a category.** The navbar label (`messages_en:6`) refers to the category titled "Admin" (`create.sql:113`).
  - **Judgement:** next to the account links it reads like a link to an admin area.
- **The log-in and sign-up pages are dead ends.** The log-in page links only to sign-up (`login.jsp:37-42`). The sign-up page has no links at all (`signin.jsp:15-42`). Neither page links back to the blog.
- **The navbar never marks the current page or category.** No "active" style exists in either stylesheet.

### 3.3 Forms

- **Log in** (`login.jsp:23-36`):
  - email (`type="email"`) and password fields, both with correctly associated labels from the bundle (`:24-29`), and both `required` (develop);
  - if the login fails, the email is not kept, because the input has no `value` (`:25`);
  - the failure message comes from Java in English: "Invalid data" or "Wrong password or login" (`LoginAction.java:60,68`);
  - no "forgot password", no "remember me".
- **Sign up** (`signin.jsp:24-39`):
  - **Fields.** Email, login and password, all `required` (develop).
    - The email field is `type="text"` (`:26`), so the browser does not check the format.
    - Its label points at the login field (`for="login"`, `:25`), which leaves the email input unlabelled.
    - **On develop:** the login field's name `login` does not match the parameter the action reads (`userLogin`), so the form cannot succeed (review B8).
  - **Missing fields.**
    - No password confirmation.
    - No name or surname fields, although the user card displays exactly those (`userDetail.jspf:4`).
  - **Validation.**
    - Neither the form nor the server enforces the 50-character limits of `u_login` and `u_email` (`create.sql:24-25`). Server validation only checks that values are not empty (`ValidationUtil.java:23-34`).
    - **On develop:** a taken email or login is reported as "user with that email|login exists" (`SignInAction.java:74`), in English, without saying which.
- **Editor** (`postWrite.jsp:18-65`):
  - **Fields (develop).** Draft/publish, category, slug, title, body and tags.
    - The category select lists the three hardcoded slugs (`:38-48`).
    - The slug is optional in the form but must be unique in the database (review F6); nothing generates it.
    - Tags are one text field split on whitespace (`SendPostAction.java:87`).
    - The 75-character title limit (`create.sql:45`) is not enforced.
  - **The body is never empty.** The text area's initial content is the message `blog.text` plus "..." (`:57`); today that renders as `???blog.text???...` (review B9) and is submitted unless deleted.
  - **Errors are never shown.** The action sets `write_failure` (or the misspelt `write_faqilure`) and `failure_message`, which the page does not display (review B11).
- **Comment** (`postDetail.jsp:61-71`, develop): one text area that starts with "...", and a button labelled `???blog.send???`.
- **No form anywhere** keeps the user's input after an error or shows an error next to the field it concerns. `required` is used on the log-in and sign-up fields and the editor's title only.

### 3.4 Feedback, errors and empty states

- **One message for everything.** "Some error happened. No posts..." (`post.jspf:3`) is shown for:
  - an empty database;
  - an empty or unknown category or tag;
  - missing parameters;
  - a database error;
  - a user with no posts (`userPost.jsp:6`);
  - **on develop**, an unknown or empty post slug (`PostDetailAction.java:50-57`), and an unknown user on the "Posts" and "Comments" tabs when the lookup returns empty.

  An ordinary empty result is reported as an error (review B6).
- **Unknown action, unknown user.** An unknown action name gives Tomcat's 500 page with a stack trace (review B1, A6). **On develop** so does an unknown login or a user without a `user_info` row on the profile, posts, comments and home pages, and an unknown email at log-in (review B10). There is no "not found" page.
- **Post page.** The "Some error happened. No post..." branch (`postDetail.jsp:4-5`) can no longer be reached, because a missing post now goes to `main.jsp`. The comment block is outside the `c:choose` (`postDetail.jsp:54-109`).
- **User card.** It has no empty-state check (`userDetail.jspf:4-7`), but on develop no action renders it without a user any more.
- **User's comments page.**
  - The "No comments yet..." branch (`userComment.jsp:6-8`) can never run. Every post in that list comes from a join on the user's comments (`PostRepositoryImpl.java:110-118`), so it always has at least one.
  - A user with no comments gets the card and nothing below it.
- **Log-in and sign-up failures.** These are the only real error messages in the app, shown through `failure_message` (`login.jsp:30-34`, `signin.jsp:33-37`), in English only.
- **No confirmations.** Nothing confirms a registration, a login, a saved post or a comment; each redirects home silently.

### 3.5 Consistency between pages

- **Two page shells.** The templated pages use `main.css`. The standalone log-in and sign-up pages use `login.css`, and get `main.css` as well through the prelude.
- **Inline styles.** `postWrite.jsp` (its rows and buttons), the comment form (`postDetail.jsp:65,68-69`) and `userComment.jsp:12` are styled inline, and so are several navbar items (`navbar.jspf:6,27,30,32,38,44,51,54,58`). Everything else uses classes.
- **The category looks different on different pages.** On cards it is a bordered box (`main.css:180-188`). On the post page it is a plain unstyled link with a label (`postDetail.jsp:38-47`).
- **Profile and My page are identical**, and on either page the "Profile" tab points to the page you are already on.
- **Timestamps** are printed raw everywhere (`post.jspf:20`, `postDetail.jsp:20,97`, `userComment.jsp:34`). A draft in its author's list has no date at all.
- **Page titles** are a mix:
  - localised on log-in and sign-up;
  - fixed English elsewhere ("Blog" `main.jsp:1`, "Write Post" `postWrite.jsp:1`);
  - the post title or the user's login on the remaining pages, and blank when that object is missing.
- **Two `<h1>Blog</h1>` per page**, one in the header (`header.jspf:3`) and one in the footer (`base.tag:25`). The post title on its own page is an `<h2>` (`postDetail.jsp:25-27`).
- **"Comments:3"** is printed with no space after the colon (`postDetail.jsp:76`).

### 3.6 Responsiveness

- **No mobile support in the code.**
  - No page has `<meta name="viewport">`.
  - Neither stylesheet has an `@media` rule.
  - The content column is always 60% of the window (`main.css:54-56`).
  - The log-in card is a fixed 450px (`login.css:28-34`).
  - Navbar items float left and right (`main.css:98`, `navbar.jspf:27,32,38,44,51,58`).
- **Inferred:**
  - Phones lay the page out at a desktop width and zoom out, so text is small.
  - Adding a viewport tag alone would make the column about 60% of a phone screen. The 450px card would then overflow, and the floated navbar would wrap unpredictably.
  - The language menu opens only on hover (`main.css:69-71`). How a tap behaves depends on the mobile browser.

### 3.7 Accessibility basics

- **No page language.** `<html>` has no `lang` attribute (`base.tag:7`, `login.jsp:4`, `signin.jsp:4`), although the UI and the posts come in two languages.
  - **Inferred:** screen readers will read one of the two languages with the wrong pronunciation.
- **Keyboard users cannot change language.** The menu's links are `display:none` until hover (`main.css:69-79`), and the trigger is a plain `<span>` (`language.jspf:2-4`).
  - **Inferred:** hidden elements cannot receive focus, and a span is not focusable.
- **Text contrast.** These ratios were computed from the CSS colours with the WCAG formula; normal-size text needs 4.5:1.
  - Navbar links, `#909090` on white: 3.2:1 (`main.css:101`).
  - The hover colour `#00f0ee` on white: 1.4:1 (`main.css:16-18,104-106`).
  - The "More" button on hover, white on `#00f0ee`: 1.4:1 (`main.css:205-208`).
  - The `@login` on the user card, `#ce3ff1`: 3.8:1 (`main.css:131-134`).
  - Ordinary links, `#555` on white: 7.5:1, which is fine.
- **Links are not underlined** (`main.css:11-14`). Only their grey colour sets them apart from body text.
- **No landmark elements.** Every region is a `<div>`; the code has no `nav`, `main`, `header`, `footer` or `article` element. The heading structure is the one described in 3.5.
- **Forms.**
  - The sign-up email field has no label of its own (3.3), and error messages are not tied to the field they concern.
  - **On develop:** the editor's slug, title, body and tags fields and the comment box have no label, only placeholders or default text.
- **What is fine:**
  - user content is escaped everywhere except the navbar login (review A3);
  - the log-in form's labels are correct;
  - default focus outlines are not removed.

### 3.8 Localisation (English and Russian)

- **The bundles.** Each has 20 keys (`messages_en:1-22`, `messages_ru:1-22`); develop added `blog.notregistered` and `blog.accountcreate`. They cover:
  - navbar and menu labels;
  - "More";
  - the profile tabs;
  - the form titles, the email, login and password labels, and the log-in page's "Not registered? Create an Account".
- **All 20 keys are used, and 13 more are missing (develop).** The new pages use `blog.logout`, `blog.type`, `blog.draft`, `blog.publish`, `blog.category`, `blog.slug`, `blog.title`, `blog.text`, `blog.tag`, `blog.save`, `blog.cantwritecomment`, `blog.send` and `blog.nocomment`, which neither bundle defines (review B9).
- **Russian has one key left in English:** `blog.userLogin=Login` (`messages_ru:13`). **On develop** `blog.passwd` is translated ("Пароль"). `blog.email=Email` is the same in both, which is acceptable.
- **Hardcoded English (complete list on develop):**
  - **Lists and posts:** `post.jspf:3`; `tag.jspf:3,6`; `postDetail.jsp:5` and the comment box's "..." (`:66`); `userComment.jsp:7`.
  - **Form placeholders:** "Email" (`login.jsp:25`, `signin.jsp:26`) and "Login" (`signin.jsp:28`).
  - **Page titles:** `main.jsp:1`, `postWrite.jsp:1`.
  - **Messages set in Java:** `LoginAction.java:60,68`, `SignInAction.java:66,74`, `SendPostAction.java:83,98`, `SendCommentAction.java:58`.
  - The "Blog" brand in the header and footer is reasonably left as it is.
- **Category names mix languages.** Category titles come from one database column in one language (`c_title`, `create.sql:112-114`) and appear on post cards (`post.jspf:43`) and the post page (`postDetail.jsp:45`). The navbar and the editor's select, by contrast, use translated keys.
  - **Inferred:** in Russian the navbar says "Разработка" while the cards say "Development".
- **Dates are never localised.** No `fmt:formatDate` is used anywhere.
- **The language choice is fragile.** It lives only in the session.
  - It defaults to `en` (`LocaleFilter.java:29-31`).
  - It ignores the browser's language.
  - It is forgotten when the session expires.
  - The Russian bundle is UTF-8 without escapes, which shows garbled text on the declared Java 8 runtime (review B7). On JDK 25 the Russian UI renders correctly (observed 2026-11-16).
- **Posts are shown in whatever language they were written.** The seed has two Russian and two English posts (`create.sql:118-139`), and every post is shown whatever the UI language.
  - **Judgement:** acceptable for now; see S9.

### 3.9 How content is presented

- **Dates.** Timestamps are `java.sql.Timestamp` printed through `c:out`.
  - **Observed (2026-11-16):** they appear in `Timestamp.toString()` form, for example `2026-11-16 18:11:27.0`.
- **Paragraphs are lost.** The post body is printed into a single `<p>` (`postDetail.jsp:30-32`), and no CSS rule preserves line breaks: `white-space` appears in neither stylesheet.
  - **Inferred:** multi-paragraph posts, which the seed posts are (`create.sql:119-121`), run together as one block. Comments behave the same way.
- **Plain text only.** No links, images, code blocks or emphasis. `c:out` escapes HTML, which is the safe default.
- **Slugs.** The seed slugs are numbers (`'228603'`, `create.sql:121`). **On develop** the author types the slug in the editor (`postWrite.jsp:50-52`); no code generates one. Post URLs look like `/blog/controller?action=postDetail&postSlug=228603`.
  - **Judgement:** not memorable and not search-friendly. Writing posts (U3) needs slug generation anyway.
- **Post cards** show neither a comment count nor a reading time.

## 4. Missing functionality

Sizes are rough:
- **Small:** up to about a day; one action and/or page plus small service changes.
- **Medium:** a few days; several actions or pages, a schema change, or it depends on fixing a defect from `doc/review.md` first.
- **Large:** a week or more, or new infrastructure such as an SMTP server or file storage.

All sizes assume review stage 1 is done: the seed loads, sign-up and log-in work, there is error handling, and the missing message keys exist. Ids U, N and S below belong to this document and do not clash with the ids in `doc/review.md`. Each item says what develop already provides.

### 4.1 Intended but unfinished

**U1. Log in and log out.**
- **What:**
  - a working log-in;
  - a log-out link and action;
  - after logging in, return to the page you came from.
- **On develop:** log-out exists (`LogoutAction.java:28-35`, `navbar.jspf:32-37`); its label key is missing (review B9) and it is a GET link (review A5).
- **Why:** members cannot come back to the site today.
- **Evidence:** `LoginAction` and `login.jsp` exist but fail (review A2, B10).
- **Builds on:**
  - the `login` session attribute;
  - the navbar's logged-in branch (`navbar.jspf:25-49`);
  - `LocaleFilter` already records the last visited URL in `latest` (`LocaleFilter.java:41`), which a return-to-page redirect can reuse.
- **Size:** small. The seed must give the admin a `user_info` row (review A2). The hashing fix itself is part of review stage 1.

**U2. Registration that works, reports failures and checks input.**
- **What:**
  - make the form submit successfully (review B8);
  - show "login taken", "email taken" and "invalid email" separately and in both languages;
  - ask for the password twice;
  - optionally ask for name and surname;
  - rename "Sign in" to "Sign up".
- **On develop:** failures are reported through `signin_failure` and `failure_message` (`SignInAction.java:64-76`), a taken email or login is detected before inserting (`UserServiceImpl.java:166-167,180-191`), and a failed sign-up no longer logs anyone in (review A1). `JoinAction`, whose purpose was unclear, is gone.
- **Evidence:**
  - `ValidationUtil.isValidEmail` / `isValidLogin` / `isValidPassword` exist but only check for empty values (`ValidationUtil.java:23-34`);
  - `ui_name` and `ui_surname` exist (`create.sql:15-16`) and are displayed (`userDetail.jspf:4`), but nothing sets them.
- **Size:** small.

**U3. Writing posts.**
- **What:** make "Write Post" publish reliably. The editor needs:
  - a slug generated from the title (with Cyrillic transliteration, since half the content is Russian);
  - a "title already taken" check and messages on the form;
  - categories from the database;
  - a redirect to the new post afterwards.
- **On develop:** `SendPostAction.java:52-106` saves the post through `PostService.save`, which sets `createdAt` (`PostServiceImpl.java:192-210`). The editor has a category select, a tags field and a draft/publish choice (`postWrite.jsp:22-61`). The slug is typed by hand (review F6), errors are not shown (review B11), and the labels' keys are missing (review B9).
- **Why:** this is the core of a blog, and the navbar already offers it (`navbar.jspf:44-48`).
- **Builds on:**
  - `CategoryService.getAll` for the select;
  - `TagService.addPostTag`, which now looks tags up first;
  - `PostRepository.getByTitle` for the uniqueness check.
- **Size:** small to medium. Slug generation, validation with feedback, a role check (review A4) and the transaction for the tags (review C4).

**U4. Editing and deleting your own posts.**
- **What:** "Edit" and "Delete" on a post page, shown only to its author and to admins.
- **Why:** authors need to fix mistakes.
- **Builds on:**
  - the editor from U3;
  - `PostService.update` and `delete`, both defective (`PostServiceImpl.java:186`; review D1, F3);
  - `TagRepository.removePostTag`.
- **Size:** medium. It depends on D1 and F3, plus an ownership check.

**U5. Comments.**
- **What:**
  - more than one comment per user;
  - a delete button on your own comments;
  - after sending, return to the post;
  - editing is optional.
- **On develop:** the form exists under the post for logged-in users (`postDetail.jsp:55-74`) and `SendCommentAction` saves through `PostCommentService.save`.
- **Why:** comments are the main way readers take part, and the page already lists them.
- **Builds on:** `PostCommentService.delete` (works) and the comment list in `postDetail.jsp:75-108`.
- **Size:** small, once the schema and security fixes are in: drop `UNIQUE` on `pc_u_login` (`create.sql:63`, review F2), check the login in `SendCommentAction` (review A4), and give the form its message keys. Editing is medium because of review D1.

**U6. Newest-first lists everywhere.**
- **What:** sort newest first on the category, tag and user lists as well.
- **On develop:** the "Feed" link works and the home feed is newest first and published only (`ActionFactoryImpl.java:34`, `PostRepositoryImpl.java:120-133`).
- **Why:** blog readers expect the newest posts first. The category and tag lists still show the oldest first (`PostRepositoryImpl.java:90,102`), and the user's list is unordered (`:55,66-67`).
- **Size:** small.

**U7. Profile settings.**
- **What:**
  - a settings page to set name and surname and to change the password (asking for the current one);
  - the registration date shown on the profile.
- **Why:** the navbar link exists and crashes (now `changeSettings`, `navbar.jspf:38-43`), and the profile card shows a name that nobody can set.
- **Builds on:**
  - the `blog.profsettings` key;
  - `UserInfoService.update`, which works;
  - `UserService.update` and `changePassword`, which are defective (review D1, A2);
  - `ui_registeredAt`, already stored at registration (`UserServiceImpl.java:100`) but never displayed.
- **Size:** medium. A new action and page, the D1 fix and password checks.

**U8. Drafts and a publish step.**
- **What:**
  - list your drafts on My page, marked as drafts;
  - publish later;
  - hide unpublished posts from everyone else, including by direct link.
- **On develop:** the editor saves drafts (`SendPostAction.java:90-92`), `publishedAt` is set only on publishing (`PostServiceImpl.java:196-202`), and drafts are hidden from the feed, category and tag lists and from other users' post lists (review F4).
- **Why:** authors rarely write a post in one sitting.
- **Builds on:** the `p_published`, `p_publishedAt`, `p_createdAt` and `p_updatedAt` columns (`create.sql:47-51`). Publishing later needs the `update` fix (U4).
- **Size:** small to medium now.

**U9. Roles that mean something, and an admin area.**
- **What:**
  - only writers and admins can post;
  - an admin page to promote users to writer, delete any post or comment, and manage categories and tags.
- **Why:** the schema defines the roles, but today they change nothing (2.3). A public site with registration needs at least the ability to delete spam.
- **Builds on:**
  - the role already loaded into `User` (`UserServiceImpl.java:135-142`);
  - the empty `AuthenticationFilter` as a place for the check (review A10);
  - the delete methods and the category and tag CRUD in 2.4.
- **Size:**
  - medium for the role check (review A4, D7);
  - medium again for an admin page with users, moderation, categories and tags.

**U10. Categories from the database, and a tag index.**
- **What:**
  - build the category links in the navbar and the editor's select from the `category` table instead of three hardcoded slugs (`navbar.jspf:7-24`, `postWrite.jsp:38-48`), each with its own message key;
  - add a page listing all tags.
- **Why:** today a new category needs a code change and a new bundle key, and tags are only reachable from inside a post.
- **Builds on:** `CategoryService.getAll` (the service is instantiated on develop, but `getAll` is unused) and `TagService.getAll`.
- **Judgement:** a localised navbar then needs per-language category titles. Add a `c_title_ru` column, or accept one title per category.
- **Size:** small without per-language titles; medium with them.

**U11. A complete "Comments" tab on user pages.**
- **What:** list each post once and add a real empty state.
- **On develop:** the post links work (review B3 fixed).
- **Builds on:** `PostCommentRepository.getByUserLogin` (unused), plus one join to get post titles and slugs; or `DISTINCT` on the existing join (review F2).
- **Size:** small.

**U12. Finish the localisation.**
- **What:**
  - add the 13 missing keys (review B9);
  - move every hardcoded string in 3.8 into the bundles, including the messages set in Java;
  - translate `blog.userLogin` in `messages_ru:13`;
  - restore the language menu on the log-in and sign-up pages (removed entirely on develop);
  - set `<html lang>` from the session language.
- **On develop:** the form labels use `blog.email`, `blog.userLogin` and `blog.passwd`, and `blog.passwd` is translated.
- **Size:** small.

### 4.2 Essential blog features that are absent

**N1. Honest error, "not found" and empty states.**
- **What:**
  - a "Post not found" / "User not found" page with status 404;
  - a friendly 500 page;
  - separate messages for "no posts here yet" and "something went wrong";
  - links home from the log-in and sign-up pages;
  - a footer link that actually goes home.
- **Why:** today an ordinary empty category is reported as an error, and a mistyped link or an unknown user shows a stack trace.
- **Builds on:** the catch-all fix in review B1/B6/B10 and the fragments `post.jspf` and `userDetail.jspf`.
- **Size:** small.

**N2. Readable post text and dates.**
- **What:**
  - keep paragraphs: a `white-space: pre-line` rule, or split the text into `<p>` elements;
  - format dates for the reader's language with `fmt:formatDate`.
- **Why:** multi-paragraph posts currently run together (3.9), and dates show a trailing `.0`.
- **Builds on:** `postDetail.jsp:30-32`, `post.jspf:20,49` and the session locale already set in `fragment/base.jspf:7`.
- **Size:** small.

**N3. Pagination.**
- **What:** show N posts per page, with "older" and "newer" links, on the feed, category, tag and user lists.
- **Why:** every list loads every post, at a cost of 1 + 3N queries (review G1).
- **Builds on:** the raw-SQL list queries in `PostRepositoryImpl`. The criteria API has no LIMIT (review D4), so this goes in raw SQL; the criteria-based feed query (`getLatestPost`) would move to raw SQL too.
- **Size:** medium. Four list queries, a count query and page links.

**N4. Search.**
- **What:** a search box in the navbar; results by title and text.
- **Why:** readers cannot find an older post today.
- **Builds on:** `main.jsp` and `post.jspf` can show the results unchanged; the query is new raw SQL.
- **Size:** small with `LIKE`, which is fine at this scale. Medium with MySQL `FULLTEXT` and ranking.

**N5. A layout that works on phones.**
- **What:**
  - a viewport meta tag;
  - a fluid content width;
  - a navbar that collapses or wraps cleanly;
  - log-in and sign-up cards that fit narrow screens;
  - the remaining inline styles moved into CSS.
- **Why:** most blog reading happens on phones. Today there is no mobile layout at all (3.6).
- **Size:** medium. Two stylesheets plus inline styles in four files.

**N6. Accessibility basics.**
- **What:**
  - a `lang` attribute;
  - a language switch that works with the keyboard (a real link or button, or links that are always visible);
  - text contrast of at least 4.5:1;
  - underlined or otherwise distinguishable links;
  - one `<h1>` per page;
  - `nav` / `main` / `footer` landmarks;
  - correct form labels, including the editor's and the comment box.
- **Why:** these are cheap and help everyone (3.7).
- **Size:** small to medium.

**N7. Password reset.**
- **What:** "Forgot password?" sends a one-time link by email.
- **Why:** with open registration, members who forget their password are otherwise locked out for good.
- **Builds on:** `UserService.getByEmail` and `changePassword` (after the review D1/A2/B10 fixes).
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
| S1 | Markdown in posts (headings, links, code, emphasis) | Technical posts like the seed ones need code blocks and links | `postDetail.jsp:30-32`; one small library such as commonmark-java, with raw HTML disabled so output stays escaped | Small: render on display. Medium with a live preview in the editor |
| S2 | RSS/Atom feed | Many blog readers follow by feed; it is cheap | An action that forwards to a JSP producing XML, reusing the newest-first query (`PostService.getLatestPost`) | Small |
| S3 | Related posts under a post (same category or shared tags) | Keeps readers on the site | `PostService.getCategoryPost` and `getTagPost` already exist | Small |
| S4 | Category and tag sidebar with post counts | Shows what the blog is about at a glance | `CategoryService.getAll`, `TagService.getAll`; one GROUP BY query | Small |
| S5 | Comment count and reading time on post cards | Helps readers choose what to open | `post.jspf`; a count query (take care with N+1, review G1) | Small |
| S6 | Archive by month | Standard blog navigation for older posts | `p_publishedAt`; one GROUP BY query and a list page | Small to medium |
| S7 | Richer author pages: bio, registration date, post and comment counts, avatar | Multi-author blogs live on author identity | `userDetail.jspf`; `ui_registeredAt`; a new `ui_bio` column. Gravatar sends a hash of the email to a third party, so generated initials avatars are the private alternative | Small to medium |
| S8 | Scheduled publishing | Authors can queue posts | `p_publishedAt` plus a `p_publishedAt <= NOW()` filter; no scheduler needed once U8 exists | Small after U8 |
| S9 | Post language (RU/EN) and a feed filtered by the UI language | The UI is bilingual and so is the content (3.8) | A new `p_lang` column, an editor select, and a filter in the list queries | Medium |
| S10 | Comment moderation queue (approve before showing) | Protects an open site from spam | `post_comment` plus a new `pc_approved` column; the admin area (U9) | Medium |
| S11 | Pinned or featured posts | Keeps an introduction or an important post on top | A new `p_pinned` column and an ORDER BY | Small |
| S12 | Copy-link and share links; `<meta name="description">` and Open Graph tags | Posts get shared; links look better in messengers | `base.tag` head; the post excerpt | Small |
| S13 | sitemap.xml and readable URLs (`/blog/post/<slug>`) | Search engines; memorable links | Slugs from U3; a second servlet mapping or a rewrite rule | Small (sitemap) to medium (URLs, because every link is built as `controller?action=...`) |
| S14 | Likes or bookmarks | Lightweight reader feedback; "read later" | A new table keyed by user and post | Medium |
| S15 | "Become a writer" request that an admin approves | A path from reader to author that uses the existing roles | U9; a small request table | Medium |
| S16 | Images in posts (upload) | Design posts (one seed category) need images | Servlet 3 multipart; storage outside the WAR; serving and validation | Large |
| S17 | Email notifications (reply to your post, new comment) | Brings people back | The same SMTP setup as N7 | Large |
| S18 | About page and a footer with contact and licence | Readers want to know whose blog this is | `base.tag:23-27` (the footer only says "Blog") | Small |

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

**Prerequisite (technical, not features): review stage 1.** It covers the seed script (including the admin's `user_info` row), password hashing, the sign-up parameter mismatch (review B8), catch-all error handling, the missing message keys (review B9) and request encoding. None of the features below can be used or tested until this is done.

**Tier 1: a minimally complete blog.** Readers can read and comment; writers can publish and correct.
1. U1 log in (log-out exists on develop), and U2 working, honest registration (including renaming "Sign in").
2. U6 newest-first lists (the feed is done on develop), and N1 honest error, empty and not-found states. This also removes the crashing navbar link: hide "Profile settings" until U7 exists.
3. U3 writing posts (saving works on develop; slugs, checks and feedback remain), with the U9 role check so that only writers and admins can publish.
4. U5 comments beyond one per user, with deleting your own comments.
5. U4 editing and deleting your own posts, and admin deletion of any post or comment (the moderation part of U9).
6. N2 paragraphs and readable dates.
7. U11 the user's comments tab, and U12 the localisation clean-up.

**Tier 2: what comes next.**
- U8 drafts and publishing (saving drafts works on develop), then S8 scheduled publishing almost for free.
- U7 profile settings.
- N3 pagination (needed once there are a few dozen posts) and N4 search.
- U10 categories from the database and a tag index, and the rest of the U9 admin area (roles, categories, tags).
- N5 phone layout and N6 accessibility.
- S2 RSS and S1 Markdown.
- N7 password reset, or the admin reset stopgap first.

**Tier 3: optional.** In rough order of value for effort:
- S3 related posts;
- S5 counts on cards;
- S4 sidebar;
- S18 about page;
- S12 sharing and meta tags;
- S11 pinned posts;
- S6 archive;
- S7 author pages;
- S9 post language;
- S10 moderation queue;
- S13 sitemap and readable URLs;
- S15 writer requests;
- S14 likes;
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

- **What was run.** This review ran nothing; Maven, Tomcat and MySQL are not installed here, and the bundled JDK (Temurin 25.0.4.1 inside the VS Code Java extension, not on `PATH`) was used only to compile the sources into a scratch directory. The phase 0 work then ran the app through the Maven wrapper and Cargo (section 2 and 3 marks what it confirmed). Everything still marked **Inferred** comes from reading the code: appearance, phone rendering, hover and keyboard behaviour, the footer link and collapsed paragraphs.
- **Quirks mode** (review B4) can change box sizes and heights. Layout statements assume standards mode.
- **Contrast ratios** were computed from the CSS colour values; they were not measured on rendered pages.
- **Google Fonts.** Whether the fonts load (offline, or blocked for privacy) was not checked.
- **Russian labels on Java 8.** They render correctly on JDK 25 (observed); on a Java 8 JVM they would be garbled (review B7), which was not tried.
- **Sizes are estimates.** They assume the review fixes they name are done first.
