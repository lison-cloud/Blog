package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

class MigrationPlanTest {

    private static final LocalDateTime THEN = LocalDateTime.of(2026, 12, 14, 10, 0);

    private static final MigrationScript ONE = MigrationScript.of("V001__one.sql", "SELECT 1;");
    private static final MigrationScript TWO = MigrationScript.of("V002__two.sql", "SELECT 2;");
    private static final MigrationScript THREE = MigrationScript.of("V003__three.sql", "SELECT 3;");

    private static AppliedMigration applied(MigrationScript script) {
        return new AppliedMigration(script.version(), script.fileName(), script.checksum(), THEN, true);
    }

    @Test
    void testAnEmptyDatabaseGetsEveryScriptInOrder() throws MigrationException {
        MigrationPlan plan = MigrationPlan.of(List.of(ONE, TWO, THREE), List.of());
        assertEquals(List.of(ONE, TWO, THREE), plan.pending());
        assertTrue(plan.warnings().isEmpty());
    }

    @Test
    void testOnlyTheMissingScriptsArePending() throws MigrationException {
        assertEquals(List.of(THREE), MigrationPlan.of(List.of(ONE, TWO, THREE), List.of(applied(ONE), applied(TWO)))
                .pending());
    }

    @Test
    void testAnUpToDateDatabaseGetsNothing() throws MigrationException {
        MigrationPlan plan = MigrationPlan.of(List.of(ONE, TWO), List.of(applied(ONE), applied(TWO)));
        assertTrue(plan.pending().isEmpty());
        assertTrue(plan.warnings().isEmpty());
    }

    @Test
    void testAChangedScriptIsRefused() {
        MigrationScript edited = MigrationScript.of("V002__two.sql", "SELECT 2, 'edited';");
        MigrationException e = assertThrows(MigrationException.class,
                () -> MigrationPlan.of(List.of(ONE, edited, THREE), List.of(applied(ONE), applied(TWO))));
        assertTrue(e.getMessage().startsWith("V002__two.sql has changed since it was applied"), e.getMessage());
        assertTrue(e.getMessage().contains(TWO.checksum()), e.getMessage());
    }

    @Test
    void testAFailedScriptIsRefusedWithTheWayOut() {
        AppliedMigration failed = new AppliedMigration(2, "V002__two.sql", TWO.checksum(), THEN, false);
        MigrationException e = assertThrows(MigrationException.class,
                () -> MigrationPlan.of(List.of(ONE, TWO, THREE), List.of(applied(ONE), failed)));
        assertTrue(e.getMessage().startsWith("V002__two.sql failed or was interrupted (started 2026-12-14T10:00 UTC)"),
                e.getMessage());
        assertTrue(e.getMessage().contains("DELETE FROM schema_version WHERE sv_version = 2"), e.getMessage());
    }

    @Test
    void testAFailedRowIsRefusedEvenWhenTheBuildNoLongerHasItsScript() {
        AppliedMigration failed = new AppliedMigration(3, "V003__three.sql", THREE.checksum(), THEN, false);
        assertThrows(MigrationException.class,
                () -> MigrationPlan.of(List.of(ONE, TWO), List.of(applied(ONE), applied(TWO), failed)));
    }

    @Test
    void testAScriptAddedBelowTheAppliedOnesIsRefused() {
        MigrationException e = assertThrows(MigrationException.class,
                () -> MigrationPlan.of(List.of(ONE, TWO, THREE), List.of(applied(ONE), applied(THREE))));
        assertTrue(e.getMessage().startsWith("V002__two.sql is not applied, but a script with a higher number is "
                + "(V003)"), e.getMessage());
    }

    @Test
    void testANewerDatabaseIsOnlyAWarning() throws MigrationException {
        // a rollback: the older build runs on a schema with V003
        MigrationPlan plan = MigrationPlan.of(List.of(ONE, TWO), List.of(applied(ONE), applied(TWO), applied(THREE)));
        assertTrue(plan.pending().isEmpty());
        assertEquals(1, plan.warnings().size());
        assertTrue(plan.warnings().get(0).startsWith("V003__three.sql was applied"), plan.warnings().get(0));
    }

    @Test
    void testARenamedScriptWithTheSameTextIsOnlyAWarning() throws MigrationException {
        MigrationScript renamed = MigrationScript.of("V002__second.sql", TWO.sql());
        MigrationPlan plan = MigrationPlan.of(List.of(ONE, renamed), List.of(applied(ONE), applied(TWO)));
        assertTrue(plan.pending().isEmpty());
        assertEquals(List.of("V002__second.sql was applied as V002__two.sql; only its name has changed"),
                plan.warnings());
    }

}
