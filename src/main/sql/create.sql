-- Creates the `blog` database and its application account, and loads development seed data:
--   mysql -u root -p < src/main/sql/create.sql
-- (compose.yaml runs it when the database volume is created). It lives outside
-- src/main/resources so that it is not packaged into the WAR.
--
-- The application connects as `blog` (password `blog-dev`, the local development default in
-- db.properties), which may only read and change rows in the `blog` schema.
--
-- Seeded development accounts (local development only; every password is <login>-dev):
--
--   u_id  login       email                   role    password
--   1     admin       noadmin@yandex.com      admin   admin-dev
--   2     writer      writer@example.com      writer  writer-dev
--   3     alexey      alexey@example.com      writer  alexey-dev
--   4     fushiguro   fushiguro@example.com   writer  fushiguro-dev
--   5     designer    designer@example.com    writer  designer-dev
--   6     Andrey2008  andrey2008@example.com  user    Andrey2008-dev
--
-- The hashes are bcrypt ($2a$, cost 10) made with jBCrypt 0.4, the library the
-- application uses; it does not accept $2b$ or $2y$ hashes.

SET NAMES utf8mb4;

DROP DATABASE IF EXISTS blog;

CREATE DATABASE blog DEFAULT CHARACTER SET 'utf8mb4'
    DEFAULT COLLATE 'utf8mb4_unicode_ci';

USE blog;

-- The application's database account: SELECT, INSERT, UPDATE and DELETE on the blog schema and
-- nothing else (no DDL, no other schema, no administration). The password is a local development
-- default; a real deployment creates its own account and passes the password in BLOG_DB_PASSWORD.
-- The host is '%' because the server sees a connection through Docker's published port as coming
-- from the bridge network's gateway, not from localhost. IF NOT EXISTS keeps the account, and the
-- sessions of a running application, when this script is run again; DROP DATABASE does not
-- remove the grant.
CREATE USER IF NOT EXISTS 'blog'@'%' IDENTIFIED BY 'blog-dev';
GRANT SELECT, INSERT, UPDATE, DELETE ON blog.* TO 'blog'@'%';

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

-- user_role table 
INSERT INTO user_role(ur_role) VALUES ('admin');
INSERT INTO user_role(ur_role) VALUES ('writer');
INSERT INTO user_role(ur_role) VALUES ('user');

-- user_info table: one row per user, ui_id = u_id
INSERT INTO user_info(ui_name, ui_surname, ui_registeredAt)
VALUES ('Site', 'Administrator', '2014-06-01 09:00:00');
INSERT INTO user_info(ui_name, ui_surname, ui_registeredAt)
VALUES ('Writer', 'Just Writer', '2014-06-15 12:00:00');
INSERT INTO user_info(ui_name, ui_surname, ui_registeredAt)
VALUES ('Alexey', 'Erevan', '2020-12-20 10:30:00');
INSERT INTO user_info(ui_name, ui_surname, ui_registeredAt)
VALUES ('Megumi', 'Fushiguro', '2021-11-26 23:18:37');
INSERT INTO user_info(ui_name, ui_surname, ui_registeredAt)
VALUES ('Yuki', 'Sato', '2021-12-01 08:00:00');
INSERT INTO user_info(ui_name, ui_surname, ui_registeredAt)
VALUES ('Andrey', NULL, '2014-08-01 20:00:00');

-- a bio for writer (ui_id 2), as the settings page stores it: plain text, \n between lines
UPDATE user_info SET ui_bio = 'I write about Java and the platform under the frameworks.\n\nПишу о Java и о том, что лежит под фреймворками.'
WHERE ui_id = 2;

-- user table: role 1 admin, 2 writer, 3 user; passwords are listed at the top of this file
INSERT INTO user(u_ur_id, u_ui_id, u_email, u_login, u_passwordHash)
VALUES (1, 1, 'noadmin@yandex.com', 'admin', '$2a$10$3krCTtQK4QKtKGz5pEy8/uLkKpvdDxsgInB1B0bMfleCspDwtNQq2');
INSERT INTO user(u_ur_id, u_ui_id, u_email, u_login, u_passwordHash)
VALUES (2, 2, 'writer@example.com', 'writer', '$2a$10$VEHXeR/gnLZDn.ac9teaWe5/sW2cdsr3Th4JvnH8icjvlJb4hzJe.');
INSERT INTO user(u_ur_id, u_ui_id, u_email, u_login, u_passwordHash)
VALUES (2, 3, 'alexey@example.com', 'alexey', '$2a$10$f2LTKD42iUPRwwgxaYM4.ODcjlzmtmEskRTcwqd0i8qH6Jp5ab/Yi');
INSERT INTO user(u_ur_id, u_ui_id, u_email, u_login, u_passwordHash)
VALUES (2, 4, 'fushiguro@example.com', 'fushiguro', '$2a$10$/cphvBYnMWQM6CObNXZJJeMrXeLnUtKR1NiCQ8HFcPpL/zXtAZ.MS');
INSERT INTO user(u_ur_id, u_ui_id, u_email, u_login, u_passwordHash)
VALUES (2, 5, 'designer@example.com', 'designer', '$2a$10$TaVY9PHHNwtE5c/Hd8RNnuMUiVaMrOQk5VDr7iHydXlVoywilyzv2');
INSERT INTO user(u_ur_id, u_ui_id, u_email, u_login, u_passwordHash)
VALUES (3, 6, 'andrey2008@example.com', 'Andrey2008', '$2a$10$0uNMNhsxr//txDO190rHx.2OIvKM4JMxfKMRIvY5wUSXy2TCdVpRO');

-- category table
INSERT INTO category(c_title_en, c_title_ru, c_slug) VALUES ('Development', 'Разработка', 'develop');
INSERT INTO category(c_title_en, c_title_ru, c_slug) VALUES ('Administration', 'Администрирование', 'admin');
INSERT INTO category(c_title_en, c_title_ru, c_slug) VALUES ('Design', 'Дизайн', 'design');

-- post table: p_content is Markdown (view.Markdown). In the first post, WS-\\* is an escaped
-- asterisk (MySQL reads \\ as one backslash), which would otherwise start emphasis.

INSERT INTO post(p_u_id, p_c_id, p_title, p_content, p_published, p_slug, p_createdAt, p_publishedAt, p_lang)
VALUES (2, 1, 'Расширенный материал по Java 8','Не секрет, что многие Java-программисты, начиная свой путь в индустрии, уделяют большое внимание «тяжелым» технологиям — OpenJPA, Spring, JAX-RS, EJB, WS-\\*,… Это дает возможность как скорее влиться в современные корпоративные проекты, так и максимизировать скорость роста зарплаты.
Многие из них в конце концов «спускаются» до технологий лежащих в основе указанных фреймворков — JDBC, Servlet API, NIO/NIO.2. Однако прискорбно, что зачастую не остается время на детальное изучение самого языка и возможностей платформы.Речь идет не о тонкостях или экзотике, а о том, что составляет существенную часть работы фреймворка: Servlet-контейнер использует множественные ClassLoader-ы, JPA2-провайдер использует манипулирование байткодом, абсолютное большинство библиотек используют Reflection API, всеобщее использование Generics только «усугубилось» с появлением функциональных интерфейсов (java.lang.function.*) и лямбд.
На недопонимание изначальной платформы (ClassLoader, Reflection API) накладываются «новвоведения» Java 5 (Generics), а теперь еще и Java 8 (методы в интерфейсах, ссылки на методы, лямбды, Stream API, JSR 308: Pluggable Type Systems). Надо обратить внимание на то, что Generics + Java 8 — это не просто языковые фичи, это частично переход к функциональному стилю программирования.', 1, '228603', '2014-7-4 16:38:37','2014-7-8 16:38:37', 'ru');

INSERT INTO post(p_u_id, p_c_id, p_title, p_content, p_published, p_slug, p_createdAt, p_publishedAt, p_lang)
VALUES (3, 1, 'The most interesting C# / .NET blogs and websites',
'Let''s take a look at the list of information sources that can be useful for the C# / .NET developers. Our list includes blogs, repositories with source code, standards and accounts of developers who covers the deep aspects of the C# and .NET.',
 1, '599503', '2021-1-6 14:00:00', '2021-1-7 14:00:00', 'en');

INSERT INTO post(p_u_id, p_c_id, p_title, p_content, p_published, p_slug, p_createdAt, p_publishedAt, p_lang)
VALUES (4, 2, 'Windows and Linux (Fedora KDE): difference, configuration, dual-boot',
'I reinstalled both Windows and Linux recently on a notebook PC, and I decided to write the summary article about my experience with both OS. I\'m also going to describe how to configure each OS via command-line and set up a dual-boot system.
I couldn\'t place very detailed information about each aspect in this article, so if you think there\'s something important missing - please send me a message, I\'ll do my best to update the article.',
 1, '597959', '2021-12-26 19:11:00', '2021-12-29 19:11:00', 'en');
 
INSERT INTO post(p_u_id, p_c_id, p_title, p_content, p_published, p_slug, p_createdAt, p_publishedAt, p_lang)
VALUES (5, 3, 'Японский дизайн — больше, чем минимализм',
'Однородная страна, полная контрастов
Проблема, с которой я, как дизайнер презентаций, сталкиваюсь чаще всего, — это необходимость втиснуть большой объем информации на минимальное количество слайдов (так хочет клиент) и при этом разместить информацию эстетически привлекательно.
«Это невозможно» — думаю я, переставляя текстовые блоки, словно игрок в Тетрис. Но внезапно мне приходит мысль, что именно в этом преуспели японцы. Просто взгляните на их меню, на их журналы, брошюры или даже на улицы японских городов.',
 1, '596679', '2021-12-29 11:43:00','2022-1-1 11:43:00', 'ru');
 
 

-- the word counts of the posts' texts, as PostService.save would have stored them
-- (service.util.ReadingTime.words; PostRepositoryImplIT checks them)
UPDATE post SET p_wordCount = 163 WHERE p_id = 1;
UPDATE post SET p_wordCount = 42 WHERE p_id = 2;
UPDATE post SET p_wordCount = 76 WHERE p_id = 3;
UPDATE post SET p_wordCount = 71 WHERE p_id = 4;

-- comment table: user 6 is Andrey2008, user 2 is writer. Every seeded comment is approved, so
-- Andrey2008's next comments appear at once; a member who signs up waits for an admin's approval.
INSERT INTO post_comment(pc_p_id, pc_u_id, pc_text, pc_publishedAt, pc_approved)
VALUES (1, 6, 'Cool', '2014-08-4 22:00:00', 1);
INSERT INTO post_comment(pc_p_id, pc_u_id, pc_text, pc_publishedAt, pc_approved)
VALUES (3, 6, 'Thanks, the dual-boot part was exactly what I needed.', '2022-01-02 10:15:00', 1);
INSERT INTO post_comment(pc_p_id, pc_u_id, pc_text, pc_publishedAt, pc_approved)
VALUES (4, 2, 'Отличная статья, спасибо!', '2022-01-03 18:40:00', 1);

-- tag table 

INSERT INTO tag(t_title) VALUES ('Big Data');
INSERT INTO tag(t_title) VALUES ('SQL');
INSERT INTO tag(t_title) VALUES ('Java');
INSERT INTO tag(t_title) VALUES ('C++');
INSERT INTO tag(t_title) VALUES ('C#');
INSERT INTO tag(t_title) VALUES ('.NET');
INSERT INTO tag(t_title) VALUES ('C');

INSERT INTO tag(t_title) VALUES ('Windows');
INSERT INTO tag(t_title) VALUES ('Linux');
INSERT INTO tag(t_title) VALUES ('*nix');
INSERT INTO tag(t_title) VALUES ('Software');
INSERT INTO tag(t_title) VALUES ('Information Security');
INSERT INTO tag(t_title) VALUES ('Network technologies');

INSERT INTO tag(t_title) VALUES ('Web design');
INSERT INTO tag(t_title) VALUES ('Graphic design');
INSERT INTO tag(t_title) VALUES ('Game design');
INSERT INTO tag(t_title) VALUES ('Design');
INSERT INTO tag(t_title) VALUES ('Branding');
INSERT INTO tag(t_title) VALUES ('Working with video');
INSERT INTO tag(t_title) VALUES ('Website development');
INSERT INTO tag(t_title) VALUES ('Interfaces');

-- post_tag: 1 Java; 2 C#, .NET; 3 Linux, *nix, Software; 4 Web design, Graphic design
INSERT INTO post_tag(pt_p_id, pt_t_id) VALUES (1, 3);
INSERT INTO post_tag(pt_p_id, pt_t_id) VALUES (2, 5);
INSERT INTO post_tag(pt_p_id, pt_t_id) VALUES (2, 6);
INSERT INTO post_tag(pt_p_id, pt_t_id) VALUES (3, 9);
INSERT INTO post_tag(pt_p_id, pt_t_id) VALUES (3, 10);
INSERT INTO post_tag(pt_p_id, pt_t_id) VALUES (3, 11);
INSERT INTO post_tag(pt_p_id, pt_t_id) VALUES (4, 14);
INSERT INTO post_tag(pt_p_id, pt_t_id) VALUES (4, 15);