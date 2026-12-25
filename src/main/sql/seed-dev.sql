-- Development seed data for the blog: accounts, categories, posts, comments and tags. Local
-- development and the integration tests only; never run it against a real database. It lives
-- outside src/main/resources so that it is not packaged into the WAR.
--
-- Load it into a database the migrations have built (doc: README, "Database"):
--   mysql -u root -p < src/main/sql/seed-dev.sql
-- (compose.yaml's db does it on first start, IntegrationDatabase.fresh() before every test).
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

USE blog;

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

-- user table: role 1 admin, 2 writer, 3 user (V001__schema.sql); passwords are listed at the top of this file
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