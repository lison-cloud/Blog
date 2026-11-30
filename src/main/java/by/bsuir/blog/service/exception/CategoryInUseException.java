package by.bsuir.blog.service.exception;

/** The category cannot be deleted because posts use it (see {@code CategoryService.delete}) */
public class CategoryInUseException
    extends CategoryServiceException {

    private static final long serialVersionUID = 1L;

    public CategoryInUseException(String message, Throwable cause) {
        super(message, cause);
    }

}
