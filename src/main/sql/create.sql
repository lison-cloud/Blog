-- Local development only: drops and recreates the empty `blog` database and creates the two
-- accounts that work on it. The tables come from the migrations (src/main/resources/db/migrations,
-- applied by by.bsuir.blog.migrate.Migrate), the development data from seed-dev.sql:
--
--   mysql -u root -p < src/main/sql/create.sql
--   ./mvnw -q compile exec:exec@migrate
--   mysql -u root -p < src/main/sql/seed-dev.sql
--
-- compose.yaml's db does the same on first start (docker-init.sh), and
-- IntegrationDatabase.fresh() before every integration test. It lives outside src/main/resources
-- so that it is not packaged into the WAR. Never run it against a real database: it drops it.
--
-- Accounts (local development defaults; a real deployment creates its own, OpenTofu in the cloud):
--   blog / blog-dev                  the application (db.properties): rows only, granted by
--                                    V002__grants.sql
--   blog-migrate / blog-migrate-dev  the migration runner: everything on blog.*, with the GRANT
--                                    OPTION that V002__grants.sql needs, as the runner's IAM
--                                    account has in Google Cloud
-- The host is '%' because the server sees a connection through Docker's published port as coming
-- from the bridge network's gateway, not from localhost. IF NOT EXISTS keeps the accounts, and the
-- sessions of a running application, when this script is run again; DROP DATABASE does not remove
-- their grants.

SET NAMES utf8mb4;

DROP DATABASE IF EXISTS blog;

CREATE DATABASE blog DEFAULT CHARACTER SET 'utf8mb4'
    DEFAULT COLLATE 'utf8mb4_unicode_ci';

CREATE USER IF NOT EXISTS 'blog'@'%' IDENTIFIED BY 'blog-dev';

CREATE USER IF NOT EXISTS 'blog-migrate'@'%' IDENTIFIED BY 'blog-migrate-dev';
GRANT ALL PRIVILEGES ON blog.* TO 'blog-migrate'@'%' WITH GRANT OPTION;
