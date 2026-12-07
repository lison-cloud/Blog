# Manual screen-reader checklist

*Written in phase 6 part 2 (2026-11-29). No screen reader could run where the phase was carried out, so this is the part of `doc/plan.md` phase 6, item 4, left to a person. What the automated checks already cover, and what they cannot, is at the end.*

## Setup

- **NVDA** (Windows, free) with **Firefox** and with **Chrome**; **VoiceOver** (macOS: Cmd+F5; iOS: Settings → Accessibility) with **Safari**. One pairing is the minimum; NVDA + Firefox and VoiceOver + Safari cover the two engines the phase-5 checks never ran.
- Start from a fresh database (`docker compose down -v && docker compose up -d --wait db`) and `./mvnw verify cargo:run`, then open `http://localhost:8080/blog/`. Accounts: `writer@example.com` / `writer-dev`, `noadmin@yandex.com` / `admin-dev`; for steps 12 and 14 sign up a new member (Andrey2008's comments are approved already).
- In Safari, turn on Settings → Advanced → "Press Tab to highlight each item on a webpage" (or use Option+Tab): by default Safari's Tab skips links.
- Do the walk in English, then switch to Russian and repeat steps 1, 2 and 4: the voice should change language with `<html lang>`.

## Walk

Write down for each step what was announced when it differs from the expectation.

1. **Page arrival (feed).** The window title is announced ("Blog" on the feed, "<page> — Blog" on other pages, for example "Tags — Blog"). The landmarks list (NVDA: D / Insert+F7; VoiceOver: rotor → Landmarks) has banner, the "Main menu" navigation with a search landmark in it, main and content info. The headings list (H / rotor → Headings) has exactly one level-1 heading, the page's own, and every post title as level 2.
2. **Skip link.** The first Tab says "Skip to content, link"; Enter moves the reading position to the start of the main content, not to the top of the page.
3. **Language menu.** Tab reaches "Language, button, collapsed"; Enter or Space says "expanded"; the two links follow, the current one marked ("English, current" or similar); following "Russian" reloads the same page in Russian.
4. **Phone menu.** On a phone, or a window narrower than about 770 px: "Menu, button, collapsed"; after Enter, "expanded", and the navbar's links, the search field ("Search", edit) and the account links can be reached in order. The current page's link is announced as current.
5. **A post.** The title is the level-1 heading; author, date ("November 29, 2026, 9:13 PM UTC"), tags and category are read in order; "Comments: n" is a region and a level-2 heading; a code block that scrolls can be focused and its text read.
6. **Log in with a wrong password.** After submitting, "Wrong email or password." is announced at once (it is an alert) without moving there by hand; the email and password fields are announced as "invalid" and read the message as their description.
7. **Log in correctly, comment.** The comment field says "Your comment, required, edit, multi-line"; sending an empty comment announces "The comment is empty…"; a real one appears in the list. *Known:* every comment's delete button is only "Delete", and the post's links "Edit" and "Delete" do not name the post; in a list of buttons they cannot be told apart (`review.md`, phase 6 part 2).
8. **Write a post** (as writer). Every field is announced with its label; "Title, required"; the hints of the date and text fields are read as descriptions; saving a taken title announces the error and marks the title invalid.
9. **Profile settings.** Three forms, each with its own heading; a wrong current password announces "The current password is wrong. Nothing was changed." and marks the three password fields invalid.
10. **Admin users** (as admin). The table is a named region ("Users") that can be focused and scrolled; table navigation (NVDA: Ctrl+Alt+arrows; VoiceOver: VO+arrows) reads the column headers with each cell. Each row's role select is "Role"; *known:* its "Change", "Reset password" and "Delete" buttons do not name the user outside table navigation.
11. **Copy link** (phase 8 part 3). Under a published post, after the address: "Copy link, button"; pressing it announces "Link copied." without moving the focus (a polite status region), and the address can be pasted elsewhere. With JavaScript off the button is absent and the address link remains.
12. **A held comment** (phase 8 part 3; a newly signed-up member). Sending a first comment announces the notice "Thank you! Your comment will be shown…" on the post; the comment's line reads "Waiting for approval" after its date. Another member and an anonymous reader do not hear it at all.
13. **Moderation queue** (as admin, "Waiting comments" in the admin navigation). Each comment is a level-2 heading "On the post …"; its buttons are "Approve comment by <login>, <date> UTC" and "Delete comment by <login>, <date> UTC"; after either, the notice is announced as a status. *Known:* two comments by the same member in the same minute have the same button names.
14. **Writer requests.** As the member: "Become a writer" from the settings; the note is "What would you like to write about?, required, edit, multi-line" with its hint read as the description; an empty note announces the alert and marks the field invalid; after sending, "Your request" shows "Waiting". As admin ("Writer requests"): the table is a named region; each row's field is "Reason for declining the request of <login> (optional)" and its buttons "Approve the request of <login>" and "Decline the request of <login>".
15. **Log out.** "Log out, button" in the navbar; afterwards "Log in" and "Sign up" links are there.
16. **Error pages.** `?action=nosuchaction` announces its own heading ("Page not found" or similar) and offers a way back.

## What is automated and what is not

`src/test/browser/run.sh` (README) checks in Chromium, Firefox and WebKit: one level-1 heading, the four landmarks, no unnamed link, button or field, every refused form's alert tied to its fields with `aria-invalid` and `aria-describedby`, axe-core's WCAG 2.2 AA and best-practice rules, and the keyboard paths of steps 2–4 and 15, and the copy button of step 11 (a recorded clipboard and the status text). Its ARIA snapshots are computed by Playwright from the DOM in the same way in every engine, so they show what the markup says, not what Firefox's, WebKit's or Chromium's accessibility API passes to a screen reader, nor how a screen reader speaks it. Only a person can judge steps 1–16 as heard: whether the alert interrupts at the right moment, whether the language of the voice switches, whether "current" is announced, and whether the order makes sense.
