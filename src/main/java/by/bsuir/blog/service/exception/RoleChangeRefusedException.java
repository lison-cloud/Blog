package by.bsuir.blog.service.exception;

/**
 * A role change that would leave the blog without an admin, or an admin who tries to take their own
 * admin role away (see {@code UserService.changeRole}); nothing is changed then.
 */
public class RoleChangeRefusedException
    extends UserServiceException {

    private static final long serialVersionUID = 1L;

    /** Why the change was refused */
    public enum Reason {
        /** An admin may not demote themselves (another admin may) */
        OWN_ROLE,
        /** The user is the last admin */
        LAST_ADMIN
    }

    private final Reason reason;

    public RoleChangeRefusedException(Reason reason) {
        super("role change refused: " + reason);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }

}
