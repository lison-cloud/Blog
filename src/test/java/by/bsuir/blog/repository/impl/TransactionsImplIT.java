package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Timestamp;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.Transactions;
import by.bsuir.blog.repository.UserInfoRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.exception.RepositoryException;

/** {@link TransactionsImpl} with the real repositories on MySQL: commit, rollback, nesting */
class TransactionsImplIT {

    private static final String COUNT_INFOS = "SELECT COUNT(*) FROM blog.user_info";
    private static final String COUNT_USERS = "SELECT COUNT(*) FROM blog.user";

    private IntegrationDatabase db;
    private Transactions transactions;
    private UserRepository users;
    private UserInfoRepository userInfos;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.transactions = new TransactionsImpl(this.db.entityManagerFactory().transactionManager());
        this.users = new UserRepositoryImpl(this.db.entityManager(), this.db.metadata());
        this.userInfos = new UserInfoRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private static UserInfo info() {
        UserInfo info = new UserInfo();
        info.setRegisteredAt(Timestamp.valueOf("2026-11-20 10:00:00"));
        return info;
    }

    private static UserEntity user(String login, long roleId) {
        UserEntity user = new UserEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        user.setPasswordHash("$2a$10$3krCTtQK4QKtKGz5pEy8/uLkKpvdDxsgInB1B0bMfleCspDwtNQq2");
        user.setUserRoleId(roleId);
        return user;
    }

    /** The user_info row, then the user row that refers to it */
    private long addUser(String login, long roleId) throws RepositoryException {
        UserEntity user = user(login, roleId);
        user.setUserInfoId(this.userInfos.add(info()));
        return this.users.add(user);
    }

    @Test
    void testWorkThatReturnsCommitsEveryRow() throws Exception {
        long id = this.transactions.inTransaction(() -> addUser("boris", 3));

        assertEquals(7, this.db.count(COUNT_INFOS));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.user WHERE u_id = ? AND u_login = 'boris'", id));
    }

    @Test
    void testFailureAfterTheFirstInsertLeavesNoRowBehind() throws Exception {
        // the user row refers to a role that does not exist, so its insert fails after user_info's
        assertThrows(RepositoryException.class, () -> this.transactions.inTransaction(() -> addUser("boris", 99)));

        assertEquals(6, this.db.count(COUNT_INFOS));
        assertEquals(6, this.db.count(COUNT_USERS));
    }

    @Test
    void testExceptionOfTheWorkRollsBackAndPropagates() throws Exception {
        IllegalStateException failure = new IllegalStateException("after both inserts");

        assertSame(failure, assertThrows(IllegalStateException.class, () -> this.transactions.inTransaction(() -> {
            addUser("boris", 3);
            throw failure;
        })));

        assertEquals(6, this.db.count(COUNT_INFOS));
        assertEquals(6, this.db.count(COUNT_USERS));
    }

    @Test
    void testNestedWorkJoinsAndItsFailureRollsBackTheOuterWork() throws Exception {
        assertThrows(RepositoryException.class, () -> this.transactions.inTransaction(() -> {
            addUser("boris", 3);
            try {
                this.transactions.inTransaction(() -> addUser("vera", 99));
            } catch (RepositoryException e) {
                // swallowed by the outer work, but the transaction must not commit
            }
            return null;
        }));

        assertEquals(6, this.db.count(COUNT_INFOS));
        assertEquals(6, this.db.count(COUNT_USERS));
    }

    @Test
    void testRowsWrittenOutsideATransactionStayWhenALaterOneFails() throws Exception {
        addUser("boris", 3);
        assertThrows(RepositoryException.class, () -> this.transactions.inTransaction(() -> addUser("vera", 99)));

        assertEquals(7, this.db.count(COUNT_INFOS));
        assertEquals(7, this.db.count(COUNT_USERS));
    }

}
