package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.UserRoleRepository;

/** {@link UserRoleRepositoryImpl} reads the user_role table (review D7), not a copy of the seed */
class UserRoleRepositoryImplIT {

    private IntegrationDatabase db;
    private UserRoleRepository roles;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.roles = new UserRoleRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    @Test
    void testGetByRoleAndFindReadTheSeededRoles() throws Exception {
        assertEquals(1, this.roles.getByRole("admin").get().getId());
        assertEquals(2, this.roles.getByRole("writer").get().getId());
        assertEquals(3, this.roles.getByRole("user").get().getId());
        assertEquals("writer", this.roles.find(2).get().getRole());
        assertEquals(3, this.roles.getAll().size());
    }

    @Test
    void testUnknownRoleOrIdGivesEmpty() throws Exception {
        assertFalse(this.roles.getByRole("moderator").isPresent());
        assertFalse(this.roles.find(99).isPresent());
    }

    @Test
    void testARoleAddedToTheTableIsFound() throws Exception {
        long id = this.roles.add(new UserRole(0, "moderator"));

        assertEquals(id, this.roles.getByRole("moderator").get().getId());
        assertEquals("moderator", this.roles.find(id).get().getRole());
    }

}
