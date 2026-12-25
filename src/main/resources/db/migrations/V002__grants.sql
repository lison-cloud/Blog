-- V002: the privileges of the application's account `blog`: it reads and changes rows in the blog
-- schema and nothing else (no DDL, no other schema, no administration).
--
-- Released: never edit this file; a change of privileges is a new script.
--
-- The account itself is not made here, because its password is not the schema's business:
-- locally src/main/sql/create.sql creates 'blog'@'%' (password blog-dev), in Google Cloud OpenTofu
-- creates it with a generated password. GRANT does not create an account, so this script fails
-- until the account exists. The runner's account needs the GRANT OPTION on blog.* to run it.
GRANT SELECT, INSERT, UPDATE, DELETE ON blog.* TO 'blog'@'%';
