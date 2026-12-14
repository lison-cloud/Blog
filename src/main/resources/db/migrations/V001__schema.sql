-- V001: the blog's schema as it was when migrations began (phase B part 4 of doc/cloud-plan.md):
-- every table, index and foreign key, and the rows of user_role, which the application needs (the
-- roles' ids 1 admin, 2 writer, 3 user are what user.u_ur_id stores).
--
-- Released: never edit this file. A schema change is a new script, V003__<what>.sql and so on
-- (MigrationChecksumsTest fails on a change here). The runner (by.bsuir.blog.migrate.Migrate)
-- applies it to the database named in its URL; it names no database itself. The tables take the
-- database's default character set and collation, utf8mb4 and utf8mb4_unicode_ci, which make
-- lookups by login, slug or title ignore case: create the database with them.

CREATE TABLE user_role (
    ur_id BIGINT UNSIGNED NOT NULL UNIQUE AUTO_INCREMENT PRIMARY KEY,
    ur_role VARCHAR(50) NOT NULL
) ENGINE = InnoDB;

CREATE TABLE user_info (
    ui_id BIGINT UNSIGNED NOT NULL UNIQUE AUTO_INCREMENT PRIMARY KEY,
    ui_name VARCHAR(50) NULL,
    ui_surname VARCHAR(50) NULL,
    -- a few lines the member writes about themselves in the settings, shown on their page as plain
    -- text (blog:paragraphs); NULL for none
    ui_bio VARCHAR(500) NULL,
    ui_registeredAt DATETIME NOT NULL
) ENGINE = InnoDB;

CREATE TABLE user (
    u_id BIGINT UNSIGNED NOT NULL UNIQUE AUTO_INCREMENT PRIMARY KEY,
    u_ui_id BIGINT UNSIGNED NULL DEFAULT NULL,
    u_ur_id BIGINT UNSIGNED NOT NULL,
    u_email VARCHAR(50) NOT NULL UNIQUE,
    u_login VARCHAR(50) NOT NULL UNIQUE,
    u_passwordHash VARCHAR(60) NOT NULL,
    FOREIGN KEY (u_ui_id) REFERENCES user_info (ui_id)
    ON DELETE CASCADE
    ON UPDATE CASCADE,
    FOREIGN KEY (u_ur_id) REFERENCES user_role (ur_id)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION
) ENGINE = InnoDB;

CREATE TABLE category (
    c_id BIGINT UNSIGNED NOT NULL UNIQUE AUTO_INCREMENT PRIMARY KEY,
    -- the category's name in English and in Russian; pages show the one in the reader's language.
    -- Each is unique in its language (without case), since readers and writers choose a category
    -- by its name in the navbar and the editor, where two of the same name could not be told apart.
    c_title_en VARCHAR(75) NOT NULL UNIQUE,
    c_title_ru VARCHAR(75) NOT NULL UNIQUE,
    -- the category's URL name, made from the English title, so one category per slug
    c_slug VARCHAR(100) NOT NULL UNIQUE
) ENGINE = InnoDB;

CREATE TABLE post (
    p_id BIGINT UNSIGNED NOT NULL UNIQUE AUTO_INCREMENT PRIMARY KEY,
    p_u_id BIGINT UNSIGNED NOT NULL,
    p_c_id BIGINT UNSIGNED NOT NULL,
    p_title VARCHAR(75) NOT NULL UNIQUE,
    p_slug VARCHAR(100) NOT NULL UNIQUE,
    p_published BOOLEAN NOT NULL DEFAULT 0,
    p_content TEXT NULL DEFAULT NULL,
    p_createdAt DATETIME NOT NULL,
    p_updatedAt DATETIME NULL DEFAULT NULL,
    p_publishedAt DATETIME NULL DEFAULT NULL,
    -- pinned by an admin: the feed lists the pinned posts the public sees before all others
    p_pinned BOOLEAN NOT NULL DEFAULT 0,
    -- the number of words of p_content's text without its Markdown, written with every save; the
    -- reading time of the cards and the post page comes from it (service.util.ReadingTime)
    p_wordCount INT UNSIGNED NOT NULL DEFAULT 0,
    -- the language the post is written in (S9), 'en' or 'ru', chosen in the editor: the post page and
    -- the cards mark its title and text with lang="..." where it differs from the page's language,
    -- and the reading lists and the RSS feed can be filtered by it (?lang=ru)
    p_lang CHAR(2) NOT NULL,
    FOREIGN KEY (p_u_id) REFERENCES user (u_id)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION,
    FOREIGN KEY (p_c_id) REFERENCES category (c_id)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION
) ENGINE = InnoDB;

CREATE TABLE post_comment (
    pc_id BIGINT UNSIGNED NOT NULL UNIQUE AUTO_INCREMENT PRIMARY KEY,
    pc_p_id BIGINT UNSIGNED NOT NULL,
    -- the author, by id: a login can change, and the author's login is read with a join
    pc_u_id BIGINT UNSIGNED NOT NULL,
    pc_text TEXT NOT NULL,
    pc_publishedAt DATETIME NOT NULL,
    -- when its author last edited its text; NULL for a comment never edited
    pc_updatedAt DATETIME NULL DEFAULT NULL,
    -- whether others see it (decision 11, moderation of new members): 0 while it waits for an
    -- admin's approval, which only a comment by a member (role user) without an approved comment
    -- does; writers' and admins' comments, and the later ones of a member an admin has approved
    -- once, are stored approved. A waiting comment is shown only to its author and to admins and
    -- counted nowhere public. Editing an approved comment keeps it approved.
    pc_approved BOOLEAN NOT NULL DEFAULT 0,
    -- the author's comments, and whether one is approved (PostCommentRepository.hasApproved)
    INDEX (pc_u_id, pc_approved),
    -- the admin's queue, oldest first
    INDEX (pc_approved, pc_publishedAt),
    FOREIGN KEY (pc_p_id) REFERENCES post (p_id)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION,
    FOREIGN KEY (pc_u_id) REFERENCES user (u_id)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION
) ENGINE = InnoDB;

CREATE TABLE tag (
    t_id BIGINT UNSIGNED NOT NULL UNIQUE AUTO_INCREMENT PRIMARY KEY,
    -- the tag's name and URL name, so one tag per title; the collation ignores case, so 'Java' and
    -- 'java' are the same tag
    t_title VARCHAR(100) NOT NULL UNIQUE
) ENGINE = InnoDB;

CREATE TABLE post_tag (
    pt_t_id BIGINT UNSIGNED NOT NULL,
    pt_p_id BIGINT UNSIGNED NOT NULL,
    PRIMARY KEY (pt_p_id, pt_t_id),
    FOREIGN KEY (pt_t_id) REFERENCES tag (t_id)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION,
    FOREIGN KEY (pt_p_id) REFERENCES post (p_id)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION
) ENGINE = InnoDB;

-- likes (S14): a member likes a post the public sees, once (the primary key), and may take the like
-- back; cards and the post page show how many a post has. A post's likes are deleted with it, first
-- and in the same transaction (PostService.delete), as its comments are; a member's go with their
-- account (ON DELETE CASCADE): a like is not content, so it does not keep a member from being
-- deleted, and it is never shown with its member's name.
CREATE TABLE post_like (
    pl_p_id BIGINT UNSIGNED NOT NULL,
    pl_u_id BIGINT UNSIGNED NOT NULL,
    pl_createdAt DATETIME NOT NULL,
    PRIMARY KEY (pl_p_id, pl_u_id),
    FOREIGN KEY (pl_p_id) REFERENCES post (p_id)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION,
    FOREIGN KEY (pl_u_id) REFERENCES user (u_id)
    ON DELETE CASCADE
    ON UPDATE NO ACTION
) ENGINE = InnoDB;

-- bookmarks (S14): a member saves a post the public sees to read it later, once (the primary key),
-- and may unsave it. The saved posts are a private list ("Saved"), newest saved first, of the posts
-- the member may still see (a post that became a draft again is left out until it is published
-- again). A post's bookmarks are deleted with it, first and in the same transaction; a member's go
-- with their account (ON DELETE CASCADE), like their likes.
CREATE TABLE bookmark (
    b_u_id BIGINT UNSIGNED NOT NULL,
    b_p_id BIGINT UNSIGNED NOT NULL,
    b_createdAt DATETIME NOT NULL,
    PRIMARY KEY (b_u_id, b_p_id),
    -- the member's list, newest saved first
    INDEX (b_u_id, b_createdAt),
    FOREIGN KEY (b_p_id) REFERENCES post (p_id)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION,
    FOREIGN KEY (b_u_id) REFERENCES user (u_id)
    ON DELETE CASCADE
    ON UPDATE NO ACTION
) ENGINE = InnoDB;

-- requests to become a writer (S15): a member (role user) asks with a short note, and an admin
-- approves it (the member's role becomes writer, which their next request sees: AccountCheck) or
-- declines it with an optional reason. A member has at most one waiting request at a time
-- (WriterRequestService checks it under a lock of the member's user row); decided ones stay as the
-- member's history. They go with the account (ON DELETE CASCADE): a request is not content, so it
-- does not keep a member from being deleted.
CREATE TABLE writer_request (
    wr_id BIGINT UNSIGNED NOT NULL UNIQUE AUTO_INCREMENT PRIMARY KEY,
    wr_u_id BIGINT UNSIGNED NOT NULL,
    -- why the member asks: plain text, shown to admins (blog:paragraphs)
    wr_note VARCHAR(500) NOT NULL,
    -- 'waiting', 'approved' or 'declined'
    wr_status VARCHAR(10) NOT NULL,
    -- an admin's reason for declining, shown to the member; NULL for none
    wr_reason VARCHAR(300) NULL DEFAULT NULL,
    wr_createdAt DATETIME NOT NULL,
    -- when an admin approved or declined it; NULL while it waits
    wr_decidedAt DATETIME NULL DEFAULT NULL,
    -- the admin's list of waiting requests, oldest first
    INDEX (wr_status, wr_createdAt),
    FOREIGN KEY (wr_u_id) REFERENCES user (u_id)
    ON DELETE CASCADE
    ON UPDATE NO ACTION
) ENGINE = InnoDB;

-- HTTP sessions (C8): every Tomcat instance reads and writes the same sessions here, so a member
-- stays logged in whichever instance answers. The cookie BLOG_SESSION holds a random 32-byte token;
-- only its SHA-256 is stored, so a copy of this table opens no session. The attributes are written
-- in the store's own typed text encoding (session.SessionAttributes), never Java serialization. An
-- idle session expires 30 minutes after its last access; expired rows are deleted, a bounded number
-- at a time, whenever a new session is created (no background thread). Not content: no foreign key.
CREATE TABLE http_session (
    -- the SHA-256 of the cookie's token, in lower-case hexadecimal
    hs_id CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL PRIMARY KEY,
    -- the attributes, e.g. account=7,writer,writer,1a2b...&lang=ru
    hs_data TEXT NOT NULL,
    -- one more at every write of the attributes, so that two requests of one session that change it
    -- at the same time do not lose each other's change
    hs_version BIGINT UNSIGNED NOT NULL,
    hs_createdAt DATETIME NOT NULL,
    hs_accessedAt DATETIME NOT NULL,
    hs_expiresAt DATETIME NOT NULL,
    -- the deletion of expired sessions
    INDEX (hs_expiresAt)
) ENGINE = InnoDB;

-- the roles, in this order: the application and the seed refer to them by id
INSERT INTO user_role(ur_role) VALUES ('admin');
INSERT INTO user_role(ur_role) VALUES ('writer');
INSERT INTO user_role(ur_role) VALUES ('user');
