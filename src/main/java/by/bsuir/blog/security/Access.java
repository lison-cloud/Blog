package by.bsuir.blog.security;

/**
 * Who may run an action. Every registered action names one (see {@link AccessRule}); the controller
 * checks it before the action runs, through {@link AccessControl}.
 */
public enum Access {

    /** Everyone, logged in or not */
    ANYONE {
        @Override
        public boolean allows(SessionUser user) {
            return true;
        }
    },

    /** Any logged-in user, whatever their role */
    MEMBER {
        @Override
        public boolean allows(SessionUser user) {
            return user != null;
        }
    },

    /** Writers and admins: the users who may write posts (doc/plan.md section 2, decision 2) */
    WRITER {
        @Override
        public boolean allows(SessionUser user) {
            return user != null && user.isWriter();
        }
    },

    /** Admins only */
    ADMIN {
        @Override
        public boolean allows(SessionUser user) {
            return user != null && user.isAdmin();
        }
    };

    /**
     * @param user
     *            the logged-in user, or null for an anonymous request
     */
    public abstract boolean allows(SessionUser user);

}
