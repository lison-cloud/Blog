package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.repository.FakeUserInfoRepository;
import by.bsuir.blog.service.UserInfoService;
import by.bsuir.blog.service.exception.ValidationException;

class UserInfoServiceImplTest {

    private final FakeUserInfoRepository userInfos = new FakeUserInfoRepository();

    private final UserInfoService service = new UserInfoServiceImpl(this.userInfos);

    private static UserInfo info(String name, String surname) {
        UserInfo info = new UserInfo();
        info.setName(name);
        info.setSurname(surname);
        info.setRegisteredAt(Timestamp.valueOf("2026-01-02 03:04:05"));
        return info;
    }

    @Test
    void testSaveReturnsTheNewIdAndGetFindsTheRow() throws Exception {
        long id = this.service.save(info("Anna", "Ivanova"));

        UserInfo stored = this.service.get(id).get();
        assertEquals("Anna", stored.getName());
        assertEquals("Ivanova", stored.getSurname());
    }

    @Test
    void testGetOfUnknownIdGivesEmpty() throws Exception {
        assertFalse(this.service.get(42).isPresent());
    }

    @Test
    void testUpdateChangesTheRow() throws Exception {
        long id = this.service.save(info("Anna", null));
        UserInfo changed = info("Anna", "Petrova");
        changed.setId(id);

        this.service.update(changed);

        assertEquals("Petrova", this.service.get(id).get().getSurname());
    }

    @Test
    void testDeleteRemovesTheRow() throws Exception {
        long kept = this.service.save(info("Anna", null));
        long deleted = this.service.save(info("Boris", null));

        this.service.delete(deleted);

        assertFalse(this.service.get(deleted).isPresent());
        assertTrue(this.service.get(kept).isPresent());
    }

    @Test
    void testRejectsMissingRowAndNonPositiveIds() {
        assertThrows(ValidationException.class, () -> this.service.save(null));
        assertThrows(ValidationException.class, () -> this.service.update(null));
        assertThrows(ValidationException.class, () -> this.service.get(0));
        assertThrows(ValidationException.class, () -> this.service.delete(-1));
        assertTrue(this.userInfos.rows().isEmpty());
    }

}
