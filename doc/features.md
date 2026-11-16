# Functionality review: Blog (`by.bsuir:blog`)

*Reviewed on 2026-11-16 by a Claude Code review agent, by reading the code (actions, services, repositories, JSPs, CSS, message bundles and `create.sql`). The app was not built, deployed or run.*

This document looks at the application as a product: what visitors and members can do today, what the UI is like, and what features are missing or worth adding. It complements `doc/arch.md` (how the code is built) and `doc/review.md` (technical defects and a technical roadmap). Technical findings are not repeated here. They are referenced by their ids in `doc/review.md`, for example "review A2".

**Path conventions.**
- Java files are relative to `src/main/java/by/bsuir/blog/`.
- `pages/`, `fragment/` and `tags/` mean `src/main/webapp/WEB-INF/pages/`, `.../fragment/` and `.../tags/template/`.
- `css/` means `src/main/webapp/css/`, and `web.xml` means `src/main/webapp/WEB-INF/web.xml`.
- `messages_en` and `messages_ru` mean `src/main/resources/Blog-messages_en.properties` and `..._ru.properties`. `create.sql` is in `src/main/resources/`.

**How to read the statements.**
- A plain statement with a `path:line` citation was checked in the code.
- **Inferred:** behaviour or appearance deduced from the code plus standard browser, servlet or Java behaviour. It was not observed, because nothing was run.
- **Judgement:** product opinion.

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

**Current state.** The app is a read-only, multi-author reading site whose write side was never finished.
- **Reading works.** A visitor can list posts, filter them by category or tag, read a post with its comments, and open an author's page with that author's posts.
- **Writing does not work.**
  - Registration creates an account that can never log in again (review A2).
  - Posting is a stub.
  - Nothing on screen can add a comment, edit a profile, log out, or use the admin and writer roles.
- **A fresh install has nothing to read.** The seed script stops before the posts (review F1), so the home page shows "Some error happened. No posts...".

The service layer is further along than the UI. Comment saving, comment deletion, category and tag CRUD, and post deletion already exist without any screen. Several of those methods fail when called (review D1, F3), which matters for effort estimates.

**UI.**
- **Judgement:** the templated pages share one simple, coherent reading layout: dark header, sticky navbar, a single column of white cards, and a footer.
- The weak points are these:
  - feedback: one "Some error happened" message covers both errors and empty results;
  - dead ends: two navbar links crash, and the log-in and sign-up pages have no way back;
  - text that is hardcoded or not translated;
  - no mobile layout at all;
  - several basic accessibility problems.

**Top missing features:**
- log-in and log-out that work;
- writing posts;
- a comment form;
- editing and deleting your own content;
- a newest-first feed with pagination;
- drafts;
- an admin role that can actually moderate;
- error and empty states that tell the truth.

Section 6 gives the order.

## 2. Current functionality by visitor type

### 2.0 What a fresh install contains

- `create.sql` creates the three roles (`create.sql:89-91`), one user `admin` (`:102-103`) and three categories (`:112-114`). It then stops at the first post insert (`:118`), as review F1 explains. So there are no posts, comments or tags.
- The only account cannot log in, for two independent reasons:
  - its password is stored in plain text (review A2);
  - it has no `user_info` row. Its `u_ui_id` is NULL (`create.sql:22,102`), and `authenticate` fails on that too (see section 7, item 1).
- **Inferred:** a first visit shows the header, the navbar, "Some error happened. No posts..." and the footer. Every category link shows the same text. The one action that succeeds is registration.

The tables below describe what the code does once the database holds valid data. On a fresh install most "Working" rows have nothing to show.

### 2.1 Anonymous visitor

| Capability | Status | Evidence | Notes |
|---|---|---|---|
| List all posts (home page) | Working | `DefaultAction.java:41-47`, `PostServiceImpl.java:62-75`, `pages/main.jsp` | Reached through the header logo (`fragment/header.jspf:3`) or `/blog`. No order (`AbstractBaseRepository.java:45-54` has no ORDER BY), no pagination, and unpublished posts are included (review F4). |
| "Feed" link in the navbar | In UI, broken | `fragment/navbar.jspf:4-6` links to `latestPost`, which is missing from `ActionFactoryImpl.java:31-41` | HTTP 500 (review B1). |
| Browse a category | Working | `navbar.jspf:7-24` (three fixed slugs), `fragment/post.jspf:39-44`, `RelatedPostAction.java:48-49`, `PostRepositoryImpl.java:94-102` | Oldest first (`PostRepositoryImpl.java:97`). An empty category shows the error text (review B6). |
| Browse a tag | Working, but only from the tag links on a post | `fragment/tag.jspf:9-14`, `RelatedPostAction.java:46-47`, `PostRepositoryImpl.java:83-91` | No page lists the tags. Oldest first (`:86`). |
| Read a post | Working for a known slug | `PostDetailAction.java:40-55`, `pages/postDetail.jsp` | An unknown slug gives HTTP 500 (`PostServiceImpl.java:121`, review B1). See 3.9 for how the text is shown. |
| Read comments | Working (read only) | `postDetail.jsp:54-89`, `PostServiceImpl.java:125-126` | |
| View an author's profile | Partly working | `UserProfileAction.java:39-54`, `pages/userProfile.jsp:1-3`, `fragment/userDetail.jspf:1-24` | The card shows name and surname, `@login` and three tabs, and nothing else. Nothing ever sets name or surname (see U7), so for registered users the name line is blank. The admin's card is empty (review D2). So is the card of a commenter who is not a registered user; the seed comment author `Andrey2008` (`create.sql:145`) is one. |
| View an author's posts | Working | `UserPostAction.java:57-59`, `pages/userPost.jsp` | No order (`PostRepositoryImpl.java:54-65`). |
| View an author's comments | In UI, broken | `UserCommentAction.java:55-57`, `pages/userComment.jsp:15-18` | Every post link has an empty slug (review B3). A user with no comments gets no message (3.4). |
| Switch language (EN/RU) | Partly working | `fragment/language.jspf:1-15`, `filter/LocaleFilter.java:33-55` | Hover-only menu on templated pages. Commented out on log-in and sign-up (`pages/login.jsp:22-24`, `pages/signin.jsp:23-25`). Many strings are not translated (3.8). |
| Register ("Sign in") | Partly working | `pages/signin.jsp`, `SignInAction.java:41-73`, `UserServiceImpl.java:79-92` | Creates the account and marks the session as logged in. But no usable password is stored (review A2), so the user cannot log in again after the session ends (30 minutes idle, `web.xml:6`). A failed registration looks exactly like a successful one and logs you in under the login you asked for (review A1). |
| Log in | In UI, broken | `pages/login.jsp`, `LoginAction.java:40-64` | Fails for every account (review A2; section 7, item 1). |
| Search, archive, RSS, pagination, about page | Absent | No action for them in `ActionFactoryImpl.java:31-41`, and no page or query | |

### 2.2 Logged-in user

Today the only way to be logged in is to have registered in the current session (2.1).

| Capability | Status | Evidence | Notes |
|---|---|---|---|
| See that you are logged in | Working | `navbar.jspf:25-43` | The navbar shows your login, "Profile settings" and "Write Post" instead of "Log in" / "Sign in". The login is printed unescaped (review A3). |
| My page | Partly working | `UserHomeAction.java:40-55`, `pages/userHome.jsp:1-3` | The same card as the public profile, with nothing personal on it: no settings, no drafts, no email. |
| Write a post | In UI, broken | `pages/postWrite.jsp`, `SendPostAction.java:36-49` | Submitting prints the post to stdout and shows "Some error happened. No posts..." (`main.jsp` with no `posts` attribute). An empty title shows the log-in page (review B7). The editor has no category, tag or draft fields. Its author line is blank and its time is a fixed "Today 15:34" (`postWrite.jsp:12-20`). |
| Edit or delete your own post | Backend only (defective) | `PostServiceImpl.java:134-169` | `update` inserts a new row (`:140`). `delete` fails for any post with comments or tags (review F3). |
| Comment on a post | Backend only | `PostCommentServiceImpl.java:88-101` | The method is complete. The schema allows each user only one comment in the whole system (review F2). |
| Edit or delete your own comment | Backend only (edit defective) | `PostCommentServiceImpl.java:104-125` | `update` fails (review D1); `delete` works. |
| Profile settings (name, surname, password) | In UI, broken; backend defective | `navbar.jspf:32-37` links to the unregistered `changeProfileSettings` (HTTP 500); `UserServiceImpl.java:167-178,207-213` | `update` and `changePassword` always fail (review D1). |
| Log out | Absent | No action exists, and nothing calls `invalidate()` | The session simply times out after 30 idle minutes (`web.xml:6`). |
| Delete your account | Backend only (defective) | `UserServiceImpl.java:181-191` | Fails for a user who has posts (review F3). |
| Drafts, publish later | Schema only | `create.sql:47,51` (`p_published`, `p_publishedAt`) | Nothing reads or sets either column for this purpose (review F4). |

### 2.3 The roles in the schema: `user`, `writer`, `admin`

- **What exists.** The `user_role` table defines `admin`, `writer` and `user` (`create.sql:89-91`). The code duplicates them in a hardcoded map (`UserRoleRepositoryImpl.java:15-21`, review D7).
- **`user`.** Every registration gets this role (`SignInAction.java:61`, `UserServiceImpl.java:84`). No screen changes a user's role. The only code that could, `UserService.update`, is defective (review D1).
- **`writer`.** There is no writer account, no way to become one, and no capability attached to the role.
  - **Judgement:** the name suggests "may publish posts".
- **`admin`.** One seeded account exists, and it cannot log in (2.0). There is no admin page, action or link.
- **Roles are never checked.** The role is loaded into the `User` object (`UserServiceImpl.java:123-130`). Apart from `SignInAction.java:61`, which sets it, no action or JSP reads `userRole`.
- **Result.** Every logged-in user has the same capabilities. "Write Post" is shown to all of them (`navbar.jspf:38-42`), and the editor is reachable even without logging in (review A4).
- **Judgement:** keep the three-role model and make it real. It fits a small multi-author blog:
  - an admin manages users, categories and moderation;
  - writers publish;
  - users comment.

### 2.4 Backend capabilities that no screen uses

This table matters for effort estimates. "Works as written" means the method would do its job if an action called it today.

| Method | Works as written? | What a screen would still need |
|---|---|---|
| `PostService.save` (`PostServiceImpl.java:147-159`) | No. `createdAt` is never set, so the insert fails (review F3) | A slug, a category id, the author's login and a publish flag; the F3 fix |
| `PostService.update` (`:134-144`) | No. It inserts a new row (`:140`) | Call `repository.update`; the D1 fix |
| `PostService.delete` (`:162-169`) | Only for posts without comments or tags (review F3) | Cascades or ordered deletes |
| `PostRepository.getAllOrderByPublishedDate` (`PostRepositoryImpl.java:116-127`) | Yes, but always oldest first (`:122`) | Pass `asc` through. The criteria API supports DESC (`mapper/impl/CriteriaSelectImpl.java:100-110`) |
| `PostRepository.getByTitle` (`:38-51`) | Yes | Useful for "title already taken" (`p_title` is UNIQUE, `create.sql:45`) |
| `PostCommentService.save` (`PostCommentServiceImpl.java:88-101`) | Yes, for each user's first comment (review F2) | A form and a trustworthy author (review A1) |
| `PostCommentService.update` (`:104-115`) | No (review D1) | The D1 fix |
| `PostCommentService.delete` (`:118-125`) | Yes | An ownership or admin check |
| `PostCommentRepository.findByUserLogin` (`PostCommentRepositoryImpl.java:38-48`) | Yes | A simpler basis for the user's comments page (U11) |
| `TagService.getAll` (`TagServiceImpl.java:37-43`) | Yes | A tag index page |
| `TagService.addTag` (`:87-100`) | Creates a duplicate tag row on every call (review F2) and is not atomic (review C4) | Look up the tag first |
| `TagService.save` / `update` / `delete` (`:57-84`) | `save` and `update` yes; `delete` fails while any post uses the tag (`create.sql:80-82`) | Admin screens |
| `TagRepository.removeTagFromPost` (`TagRepositoryImpl.java:56-64`) | Yes | The post editor |
| `CategoryService`, all five methods (`CategoryServiceImpl.java:37-83`) | Yes, except `delete` while posts use the category (`create.sql:55-57`). The service is never even instantiated (review E4) | Admin screens; a dynamic navbar (U10) |
| `UserService.userByEmail` (`UserServiceImpl.java:194-204`) | Yes for a known email. An unknown email throws an uncaught `NoSuchElementException` (`:199-201`) | Catch the empty case |
| `UserService.update` / `changePassword` (`:167-178`, `:207-213`) | No (review D1). `changePassword` would also store a salt (review A2) | The D1 and A2 fixes |
| `UserService.delete` (`:181-191`) | Only for users without posts (review F3) | A decision on what happens to their posts |
| `UserInfoService.update` (`UserInfoServiceImpl.java:59-66`) | Yes, if the object was loaded first | A settings form |

## 3. The application as written (UI review)

Nothing here was seen in a browser. Layout and appearance are read from the JSPs and CSS, and are marked **Inferred** where they go beyond what the code states. One caveat applies to all of section 3: every page renders in quirks mode (review B4), which can change sizing compared with what the CSS suggests.

### 3.1 Pages and layout

**Shared layout.** Templated pages use `tags/base.tag:13-27`:
- a dark header bar with the "Blog" title and the language menu (`fragment/header.jspf`, `css/main.css:33-67`);
- a white navbar that sticks to the top when scrolling (`main.css:87-93`);
- a content column with 20% margins on each side (`main.css:54-56`);
- a dark footer 100px high that repeats the "Blog" title (`main.css:210-220`).

**Inferred:** a centred single column about 60% of the window wide, with grey page background and white cards. Fonts are Georgia for body text and Roboto Slab from Google Fonts for the header and navbar (`fragment/style.html:1-3`, `main.css:29,35,96`).

| Page | Reached by | Shows |
|---|---|---|
| `main.jsp` (feed, category, tag) | Logo, category links, tag links | Post cards (`post.jspf:6-62`): author link, raw timestamp, title, tags, the category as a bordered box a quarter of the card wide (`main.css:180-188`), a 400-character excerpt (`post.jspf:49`) and a "More" button. |
| `postDetail.jsp` | Card title or "More" | Author, timestamp, title, full text, tags, "Category:" plus a plain link, "Comments:N" and the list of comments. No comment form. No previous/next or related posts. |
| `userProfile.jsp`, `userHome.jsp` | Author links; your own login in the navbar | Both pages are identical: only the user card (`userDetail.jspf`). |
| `userPost.jsp` | "Posts" tab | The user card plus the post list. |
| `userComment.jsp` | "Comments" tab | The user card plus one box per comment, headed by the post title. The box is styled inline (`userComment.jsp:12`). |
| `postWrite.jsp` | "Write Post" | Title field, a text area 500px high, and a "Submit" button. Almost everything is styled inline (`postWrite.jsp:2-53`). |
| `login.jsp`, `signin.jsp` | "Log in", "Sign in" | A standalone centred card (`css/login.css:24-34`). No header, navbar or footer. |

No error page, "not found" page, settings page, admin page, search results or about page exists.

### 3.2 Navigation map

```mermaid
flowchart TD
    NAV["Header and navbar<br/>(every page except log-in and sign-up)"]
    LIST["Post list: main.jsp<br/>feed, category, tag"]
    POST["Post page: postDetail.jsp"]
    USER["User pages: card and tabs<br/>userProfile, userHome, userPost, userComment"]
    WRITE["Editor: postWrite.jsp"]
    LOGIN["Log in: login.jsp<br/>no header, no link home"]
    SIGNUP["Sign in = register: signin.jsp<br/>no header, no links"]
    ERR["HTTP 500 with stack trace"]
    EMPTY["Page saying: Some error happened. No posts..."]

    NAV -->|"logo"| LIST
    NAV -->|"Development, Administration, Design"| LIST
    NAV -.->|"Feed"| ERR
    NAV -->|"Log in (anonymous)"| LOGIN
    NAV -->|"Sign in (anonymous)"| SIGNUP
    NAV -->|"own login (logged in)"| USER
    NAV -->|"Write Post (logged in)"| WRITE
    NAV -.->|"Profile settings (logged in)"| ERR
    LIST -->|"title, More"| POST
    LIST -->|"author"| USER
    LIST -->|"tag, category"| LIST
    POST -->|"author, commenter"| USER
    POST -->|"tag, category"| LIST
    USER -->|"Profile, Posts, Comments tabs"| USER
    USER -->|"post title on Posts tab"| POST
    USER -.->|"post title on Comments tab"| EMPTY
    WRITE -.->|"Submit (stub)"| EMPTY
    LOGIN -->|"Create an Account"| SIGNUP
    LOGIN -.->|"submit: no account can log in"| LOGIN
    SIGNUP -->|"submit: always looks successful"| LIST
```

Dotted arrows are links or form submissions that end in an error or a misleading page.

**Dead or misleading UI.**
- **Navbar links that crash.** "Feed" (`navbar.jspf:4-6`) and "Profile settings" (`:32-37`) both give HTTP 500 (review B1).
- **The footer link does not go home.** It is `<c:url value='' />` (`base.tag:25`), which produces `href=""`.
  - **Inferred:** clicking it reloads the current page.
- **The stylesheet `css/style.css` does not exist.** `base.tag:10-11` links it on every templated page.
  - **Inferred:** one failed request per page and no visible effect, because `main.css` comes from the prelude (`web.xml:19`).
- **The editor's author line is empty.** `postWrite.jsp:12-16` prints `${post.userLogin}`, but `WritePostAction` sets no `post`. The empty link goes to a profile with no login, which shows the error text. The time beside it is hardcoded as "Today 15:34" (`postWrite.jsp:20`).
- **Tabs on an empty card lead nowhere.** When a profile lookup fails, the tabs carry an empty `userLogin` (`userDetail.jspf:11-22`), and each one leads to `main.jsp` with the error text (`UserProfileAction.java:41-43`).
- **"No tags>".** A stray `>` in `tag.jspf:3` prints that text on every untagged post.
- **"Log in" next to "Sign in".** `messages_en:10-11` uses "Sign in" for registration, and the navbar puts the two links side by side.
  - **Judgement:** in English UIs "sign in" means log in, so this will confuse people. Use "Sign up" or "Register". The Russian labels ("Войти" / "Регистрация") are already clear.
- **"Administration" is a category.** The navbar label (`messages_en:6`) refers to the category titled "Admin" (`create.sql:113`).
  - **Judgement:** next to the account links it reads like a link to an admin area.
- **The log-in and sign-up pages are dead ends.** The log-in page links only to sign-up (`login.jsp:40-44`). The sign-up page has no links at all (`signin.jsp:15-45`). Neither page links back to the blog.
- **The sign-up error says "Login failure".** The message on the registration page reads "Login failure. Try again" (`signin.jsp:38`), and nothing ever shows it anyway (review A1).
- **The navbar never marks the current page or category.** No "active" style exists in either stylesheet.

### 3.3 Forms

- **Log in** (`login.jsp:26-39`):
  - email (`type="email"`) and password fields, both with correctly associated labels;
  - if the login fails, the email is not kept, because the input has no `value` (`:28`);
  - an empty submission redisplays the form without a message (`LoginAction.java:51-53`);
  - no "forgot password", no "remember me".
- **Sign up** (`signin.jsp:27-42`):
  - **Fields.** Email, login and password.
    - The email field is `type="text"` (`:29`), so the browser does not check the format.
    - Its label points at the login field (`for="login"`, `:28`), which leaves the email input unlabelled.
  - **Missing fields.**
    - No password confirmation.
    - No name or surname fields, although the user card displays exactly those (`userDetail.jspf:4`).
  - **Validation.**
    - Neither the form nor the server enforces the 50-character limits of `u_login` and `u_email` (`create.sql:24-25`). Server validation only checks that values are not empty (`ValidationUtil.java:23-34`).
    - **Inferred:** an over-long login fails at the database, is swallowed, and still "logs you in" (review A1).
- **Editor** (`postWrite.jsp:24-55`):
  - **Fields.** Only a title and a body.
    - No category, tags, publish/draft choice or preview.
    - The 75-character title limit (`create.sql:45`) is not enforced.
  - **Inferred: the body is never empty.** The text area starts with whitespace: a line break and indentation sit between `>` and `</textarea>` (`:48-50`). So the server's empty-body check (`SendPostAction.java:41`) does not catch an untouched body.
- **No form anywhere** marks fields `required`, keeps the user's input after an error, or shows an error next to the field it concerns.

### 3.4 Feedback, errors and empty states

- **One message for everything.** "Some error happened. No posts..." (`post.jspf:3`) is shown for:
  - an empty database;
  - an empty or unknown category or tag;
  - missing parameters;
  - a database error;
  - a user with no posts (`userPost.jsp:6`);
  - the page you land on after submitting a post.

  An ordinary empty result is reported as an error (review B6).
- **Post page.** When the post is missing, the page says "Some error happened. No post...". Below that it still shows "Comments:0" and "No comments yet...", because the comment block is outside the `c:choose` (`postDetail.jsp:3-5,54-62`).
- **Unknown post or action.** An unknown post slug or action name gives Tomcat's 500 page with a stack trace (review B1, A6). There is no "not found" page.
- **User card.** It has no empty-state check. A failed lookup renders "@", a blank name and tabs that lead nowhere (`userDetail.jspf:4-7`).
- **User's comments page.**
  - The "No comments yet..." branch (`userComment.jsp:6-8`) can never run. Every post in that list comes from a join on the user's comments (`PostRepositoryImpl.java:107-109`), so it always has at least one.
  - A user with no comments gets the card and nothing below it.
- **Log-in failure.** This is the only real error message in the app: "Login failure. Try again" (`login.jsp:33-37`), in English only.
- **No confirmations.** Nothing confirms a registration, a login (`LoginAction.java:62-63` redirects home silently) or a submitted post.

### 3.5 Consistency between pages

- **Two page shells.** The templated pages use `main.css`. The standalone log-in and sign-up pages use `login.css`, and get `main.css` as well through the prelude.
- **Inline styles.** `postWrite.jsp` and `userComment.jsp:12` are styled inline, and so are several navbar items (`navbar.jspf:6,27,32,38`). Everything else uses classes.
- **The category looks different on different pages.** On cards it is a bordered box (`main.css:180-188`). On the post page it is a plain unstyled link with a "Category:" label (`postDetail.jsp:38-47`).
- **Profile and My page are identical**, and on either page the "Profile" tab points to the page you are already on.
- **Timestamps** are printed raw everywhere (`post.jspf:20`, `postDetail.jsp:20,77`, `userComment.jsp:34`).
- **Page titles** are a mix:
  - localised on log-in and sign-up;
  - fixed English elsewhere ("Blog" `main.jsp:1`, "Write Post" `postWrite.jsp:1`);
  - the post title or the user's login on the remaining pages, and blank when that object is missing.
- **Two `<h1>Blog</h1>` per page**, one in the header (`header.jspf:3`) and one in the footer (`base.tag:25`). The post title on its own page is an `<h2>` (`postDetail.jsp:25-27`).
- **"Comments:3"** is printed with no space after the colon (`postDetail.jsp:56`).

### 3.6 Responsiveness

- **No mobile support in the code.**
  - No page has `<meta name="viewport">`.
  - Neither stylesheet has an `@media` rule.
  - The content column is always 60% of the window (`main.css:54-56`).
  - The log-in card is a fixed 450px (`login.css:28-34`).
  - Navbar items float left and right (`main.css:98`, `navbar.jspf:27,32,38,45,52`).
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
- **Forms.** The sign-up email field has no label of its own (3.3), and error messages are not tied to the field they concern.
- **What is fine:**
  - user content is escaped everywhere except the navbar login (review A3);
  - the log-in form's labels are correct;
  - default focus outlines are not removed.

### 3.8 Localisation (English and Russian)

- **The bundles.** Each has 18 keys (`messages_en:1-19`, `messages_ru:1-19`). They cover:
  - navbar and menu labels;
  - "More";
  - the profile tabs;
  - the form titles;
  - the password label.
- **Russian has two keys left in English:** `blog.userLogin=Login` and `blog.passwd=Password` (`messages_ru:13-14`). So the Russian log-in form says "Password".
- **Two keys are never used.** `blog.email` and `blog.userLogin` were clearly meant for the form labels, which are hardcoded instead.
- **Hardcoded English in the JSPs (complete list):**
  - **Lists and posts:** `post.jspf:3`; `tag.jspf:3,6`; `postDetail.jsp:5,39,61`; `userComment.jsp:7`.
  - **Log-in form:** `login.jsp:27,28,32,35,41-43` (label, placeholders, failure text, "Not registered? Create an Account").
  - **Sign-up form:** `signin.jsp:28,29,30,31,35,38`.
  - **Editor:** `postWrite.jsp:1,20,27,53`.
  - **Page title:** `main.jsp:1`.
  - The "Blog" brand in the header and footer is reasonably left as it is.
- **Category names mix languages.** Category titles come from one database column in one language (`c_title`, `create.sql:112-114`) and appear on post cards (`post.jspf:43`). The navbar, by contrast, uses translated keys.
  - **Inferred:** in Russian the navbar says "Разработка" while the cards say "Development".
- **Dates are never localised.** No `fmt:formatDate` is used anywhere.
- **The language choice is fragile.** It lives only in the session.
  - It defaults to `en` (`LocaleFilter.java:29-31`).
  - It ignores the browser's language.
  - It is forgotten when the session expires.
  - The Russian bundle is UTF-8 without escapes, which shows garbled text on the declared Java 8 runtime (review B7).
- **Posts are shown in whatever language they were written.** The seed has two Russian and two English posts (`create.sql:118-139`), and every post is shown whatever the UI language.
  - **Judgement:** acceptable for now; see S9.

### 3.9 How content is presented

- **Dates.** Timestamps are `java.sql.Timestamp` printed through `c:out`.
  - **Inferred:** they appear in `Timestamp.toString()` form, for example `2021-12-29 19:11:00.0`.
- **Paragraphs are lost.** The post body is printed into a single `<p>` (`postDetail.jsp:30-32`), and no CSS rule preserves line breaks: `white-space` appears in neither stylesheet.
  - **Inferred:** multi-paragraph posts, which the seed posts are (`create.sql:119-121`), run together as one block. Comments behave the same way.
- **Plain text only.** No links, images, code blocks or emphasis. `c:out` escapes HTML, which is the safe default.
- **Slugs.** The seed slugs are numbers (`'228603'`, `create.sql:121`), and no code generates slugs; `setSlug` is only called when copying between objects. Post URLs therefore look like `/blog/controller?action=postDetail&postSlug=228603`.
  - **Judgement:** not memorable and not search-friendly. Writing posts (U3) needs slug generation anyway.
- **Post cards** show neither a comment count nor a reading time.

## 4. Missing functionality

Sizes are rough:
- **Small:** up to about a day; one action and/or page plus small service changes.
- **Medium:** a few days; several actions or pages, a schema change, or it depends on fixing a defect from `doc/review.md` first.
- **Large:** a week or more, or new infrastructure such as an SMTP server or file storage.

All sizes assume review stage 1 is done: the seed loads, log-in works, the A1 hole is closed, and there is error handling. Ids U, N and S below belong to this document and do not clash with the ids in `doc/review.md`.

### 4.1 Intended but unfinished

**U1. Log in and log out.**
- **What:**
  - a working log-in;
  - a log-out link and action;
  - after logging in, return to the page you came from.
- **Why:** members cannot come back to the site today.
- **Evidence:** `LoginAction` and `login.jsp` exist but fail (review A2); no log-out action exists.
- **Builds on:**
  - the `login` session attribute;
  - the navbar's logged-in branch (`navbar.jspf:25-43`);
  - `LocaleFilter` already records the last visited URL in `latest` (`LocaleFilter.java:41`), which a return-to-page redirect can reuse.
- **Size:** small. A log-out action plus a link, and the seed must give the admin a `user_info` row (section 7, item 1). The hashing fix itself is part of review stage 1.

**U2. Registration that reports failures and checks input.**
- **What:**
  - show "login taken", "email taken" and "invalid email";
  - ask for the password twice;
  - optionally ask for name and surname;
  - rename "Sign in" to "Sign up".
- **Why:** today a failed sign-up looks like success (review A1).
- **Evidence:**
  - `signin.jsp:36-40` already reads `signin_failure`, but nothing sets it;
  - `ValidationUtil.isValidEmail` / `isValidLogin` / `isValidPassword` exist but only check for empty values (`ValidationUtil.java:23-34`);
  - `ui_name` and `ui_surname` exist (`create.sql:15-16`) and are displayed (`userDetail.jspf:4`), but nothing sets them.
- **Also:** `JoinAction` returns `null` and is not registered (`JoinAction.java:28-31`). Its purpose is unclear.
  - **Judgement:** delete it, or treat it as this sign-up.
- **Size:** small.

**U3. Writing posts.**
- **What:** make "Write Post" publish. The editor needs:
  - a category select;
  - a tags field;
  - a slug generated from the title (with Cyrillic transliteration, since half the content is Russian);
  - a "title already taken" check;
  - a redirect to the new post afterwards.
- **Why:** this is the core of a blog, and the navbar already offers it (`navbar.jspf:38-42`).
- **Evidence:** `WritePostAction` shows the editor; `SendPostAction.java:36-49` is a stub.
- **Builds on:**
  - `PostService.save` (`PostServiceImpl.java:147-159`), which needs the review F3 fix;
  - `CategoryService.getAll` for the select;
  - `TagService.addTag` (fix the duplicates, review F2);
  - `PostRepository.getByTitle` for the uniqueness check.
- **Size:** medium. Slug generation, category and tag lookups, validation, a role check (review A4) and a defect fix.

**U4. Editing and deleting your own posts.**
- **What:** "Edit" and "Delete" on a post page, shown only to its author and to admins.
- **Why:** authors need to fix mistakes.
- **Builds on:**
  - the editor from U3;
  - `PostService.update` and `delete`, both defective (`PostServiceImpl.java:140`; review D1, F3);
  - `TagRepository.removeTagFromPost`.
- **Size:** medium. It depends on D1 and F3, plus an ownership check.

**U5. Comment form.**
- **What:**
  - a text box under the comments for logged-in users;
  - a delete button on your own comments;
  - editing is optional.
- **Why:** comments are the main way readers take part, and the page already lists them.
- **Builds on:**
  - `PostCommentService.save` (complete) and `delete` (works);
  - the comment list in `postDetail.jsp:54-89`.
- **Size:** small, once two schema and security fixes are in: drop `UNIQUE` on `pc_u_login` (`create.sql:63`, review F2), and close the A1 hole so the author is real. Editing is medium because of review D1.

**U6. Newest-first feed and a working "Feed" link.**
- **What:** register the `latestPost` action, or point the link at the default action, and sort newest first everywhere, including the category and tag lists.
- **Why:** blog readers expect the newest posts first. Today the home feed is unordered and the filtered lists show the oldest first.
- **Builds on:** `PostRepository.getAllOrderByPublishedDate` (unused; always ascending at `PostRepositoryImpl.java:122`) and the ORDER BY at `:86,97`.
- **Size:** small.

**U7. Profile settings.**
- **What:**
  - a settings page to set name and surname and to change the password (asking for the current one);
  - the registration date shown on the profile.
- **Why:** the navbar link exists and crashes, and the profile card shows a name that nobody can set.
- **Builds on:**
  - `navbar.jspf:32-37` and the `blog.profsettings` key;
  - `UserInfoService.update`, which works;
  - `UserService.update` and `changePassword`, which are defective (review D1, A2);
  - `ui_registeredAt`, already stored at registration (`UserServiceImpl.java:87`) but never displayed.
- **Size:** medium. A new action and page, the D1 fix and password checks.

**U8. Drafts and a publish step.**
- **What:**
  - save a post as a draft;
  - list your drafts on My page;
  - publish later;
  - hide unpublished posts from everyone else.
- **Why:** authors rarely write a post in one sitting.
- **Builds on:** the `p_published`, `p_publishedAt`, `p_createdAt` and `p_updatedAt` columns (`create.sql:47-51`) and the matching entity fields. The missing filter is review F4.
- **Size:** medium. Every list query needs the filter, and both the editor and My page change.

**U9. Roles that mean something, and an admin area.**
- **What:**
  - only writers and admins can post;
  - an admin page to promote users to writer, delete any post or comment, and manage categories and tags.
- **Why:** the schema defines the roles, but today they change nothing (2.3). A public site with registration needs at least the ability to delete spam.
- **Builds on:**
  - the role already loaded into `User` (`UserServiceImpl.java:123-130`);
  - the delete methods and the category and tag CRUD in 2.4.
- **Size:**
  - medium for the role check (review A4, D7);
  - medium again for an admin page with users, moderation, categories and tags.

**U10. Categories from the database, and a tag index.**
- **What:**
  - build the category links from the `category` table instead of three hardcoded slugs (`navbar.jspf:7-24`), each with its own message key;
  - add a page listing all tags.
- **Why:** today a new category needs a code change and a new bundle key, and tags are only reachable from inside a post.
- **Builds on:** `CategoryService.getAll` (never instantiated) and `TagService.getAll`.
- **Judgement:** a localised navbar then needs per-language category titles. Add a `c_title_ru` column, or accept one title per category.
- **Size:** small without per-language titles; medium with them.

**U11. A working "Comments" tab on user pages.**
- **What:** fix the post links and add a real empty state.
- **Builds on:** `PostCommentRepository.findByUserLogin` (unused), plus one join to get post titles and slugs. Review B3 has the cause.
- **Size:** small.

**U12. Finish the localisation.**
- **What:**
  - move every hardcoded string in 3.8 into the bundles;
  - translate the two English values in `messages_ru:13-14`;
  - use the unused `blog.email` and `blog.userLogin` keys;
  - restore the language menu on the log-in and sign-up pages (`login.jsp:22-24`, `signin.jsp:23-25`);
  - set `<html lang>` from the session language.
- **Size:** small.

### 4.2 Essential blog features that are absent

**N1. Honest error, "not found" and empty states.**
- **What:**
  - a "Post not found" / "User not found" page with status 404;
  - a friendly 500 page;
  - separate messages for "no posts here yet" and "something went wrong";
  - links home from the log-in and sign-up pages;
  - a footer link that actually goes home.
- **Why:** today an ordinary empty category is reported as an error, and a mistyped link shows a stack trace.
- **Builds on:** the catch-all fix in review B1/B6 and the fragments `post.jspf` and `userDetail.jspf`.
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
- **Builds on:** the raw-SQL list queries in `PostRepositoryImpl`. The criteria API has no LIMIT (review D4), so this goes in raw SQL.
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
  - the editor's inline styles moved into CSS.
- **Why:** most blog reading happens on phones. Today there is no mobile layout at all (3.6).
- **Size:** medium. Two stylesheets plus inline styles in three files.

**N6. Accessibility basics.**
- **What:**
  - a `lang` attribute;
  - a language switch that works with the keyboard (a real link or button, or links that are always visible);
  - text contrast of at least 4.5:1;
  - underlined or otherwise distinguishable links;
  - one `<h1>` per page;
  - `nav` / `main` / `footer` landmarks;
  - correct form labels.
- **Why:** these are cheap and help everyone (3.7).
- **Size:** small to medium.

**N7. Password reset.**
- **What:** "Forgot password?" sends a one-time link by email.
- **Why:** with open registration, members who forget their password are otherwise locked out for good.
- **Builds on:** `UserService.userByEmail` and `changePassword` (after the review D1/A2 fixes).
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
| S2 | RSS/Atom feed | Many blog readers follow by feed; it is cheap | An action that forwards to a JSP producing XML, reusing the newest-first query (U6) | Small |
| S3 | Related posts under a post (same category or shared tags) | Keeps readers on the site | `PostService.categoryPost` and `tagPost` already exist | Small |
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

**Prerequisite (technical, not features): review stage 1.** It covers the seed script, password hashing, the A1 identity hole, catch-all error handling and request encoding. Add the admin's `user_info` row to it (section 7, item 1). None of the features below can be used or tested until this is done.

**Tier 1: a minimally complete blog.** Readers can read and comment; writers can publish and correct.
1. U1 log in and log out, and U2 honest registration (including renaming "Sign in").
2. U6 newest-first feed, and N1 honest error, empty and not-found states. This also removes the two crashing navbar links: hide "Profile settings" until U7 exists.
3. U3 writing posts, with the U9 role check so that only writers and admins can publish.
4. U5 comment form, with deleting your own comments.
5. U4 editing and deleting your own posts, and admin deletion of any post or comment (the moderation part of U9).
6. N2 paragraphs and readable dates.
7. U11 the user's comments tab, and U12 the localisation clean-up.

**Tier 2: what comes next.**
- U8 drafts and publishing, then S8 scheduled publishing almost for free.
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

## 7. Corrections and additions to `doc/arch.md` and `doc/review.md`

1. **Review A2 and the stage-1 roadmap miss a second reason the admin cannot log in.**
   - `authenticate` ends with `convertToUser` (`UserServiceImpl.java:75`).
   - That method loads `user_info` by the admin's `u_ui_id`, which is NULL (`create.sql:22,102-103`) and is read as 0 (review D2).
   - `UserInfoServiceImpl.java:38` rejects 0, so the call throws (`UserServiceImpl.java:116-118`), and `LoginAction` shows "Login failure".
   - So even with a correct bcrypt hash the admin still cannot log in. Review D2 mentions only the blank profile.
   - Stage 1 must also give the admin a `user_info` row.
2. **Review F4 says there is "no ordering".** That is only true of the home feed and the user's post list (`AbstractBaseRepository.java:45-54`, `PostRepositoryImpl.java:54-65`). The category and tag lists are ordered, oldest first (`PostRepositoryImpl.java:86,97`). The product problem is the direction as well as the gap.
3. **Review B7's list of hardcoded strings is incomplete.** It is not wrong, but it misses:
   - `signin.jsp:28-38`;
   - `userComment.jsp:7`;
   - `postWrite.jsp:1,27,53`;
   - the placeholders in `login.jsp:28,32`;
   - the two untranslated Russian values (`messages_ru:13-14`).

   Section 3.8 has the full list.
4. **`doc/arch.md` §3 Views says all links are `<c:url value=''>` plus an `action` parameter.** There are exceptions:
   - the header logo uses `<c:url value='/'/>` (`header.jspf:3`);
   - the footer link uses `<c:url value=''/>` with no parameter (`base.tag:25`), which makes it reload the current page;
   - the language links carry `language` rather than `action` (`language.jspf:6,10`).

Checked and confirmed as written in `doc/review.md`: A1, A3, A4, B1 (including the two crashing navbar links), B3, B6, F1, F2 and F3. In `doc/arch.md`, the "Unfinished features" list in §7 is also confirmed.

## 8. Not verified

- **Nothing was run.** Maven, Java, Tomcat and MySQL are not installed here. Everything marked **Inferred** comes from reading the code. That covers appearance, phone rendering, hover and keyboard behaviour, the footer link, the timestamp format, collapsed paragraphs and the text area's whitespace.
- **Quirks mode** (review B4) can change box sizes and heights. Layout statements assume standards mode.
- **Text area whitespace.** Whether `trim-directive-whitespaces` (`web.xml:21`) removes it was not tested. It should not, because that text is not whitespace-only template text.
- **Contrast ratios** were computed from the CSS colour values; they were not measured on rendered pages.
- **Google Fonts.** Whether the fonts load (offline, or blocked for privacy) was not checked.
- **Russian labels on Java 8.** Whether they are garbled depends on the JVM that runs Tomcat (review B7).
- **Sizes are estimates.** They assume the review fixes they name are done first.
