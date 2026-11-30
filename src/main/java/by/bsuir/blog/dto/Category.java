package by.bsuir.blog.dto;

import java.io.Serializable;

/**
 * A category: its title in English and in Russian, and the slug its address uses. Pages show the
 * title in the reader's language ({@link #titleIn}, or {@code <format:category>} in a view); the RSS
 * feed uses the English one.
 */
public class Category
        implements Serializable {

    private static final long serialVersionUID = 2L;

    /** The language {@link #titleIn} gives the Russian title for; every other one gets the English title */
    public static final String RUSSIAN = "ru";

    private long id;
    private String titleEn;
    private String titleRu;
    private String slug;

    public Category() {
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getTitleEn() {
        return titleEn;
    }

    public void setTitleEn(String titleEn) {
        this.titleEn = titleEn;
    }

    public String getTitleRu() {
        return titleRu;
    }

    public void setTitleRu(String titleRu) {
        this.titleRu = titleRu;
    }

    /**
     * The title in this language: the Russian one for {@code ru}, else the English one. Views call it
     * as {@code ${category.titleIn(pageLang)}}.
     */
    public String titleIn(String language) {
        return RUSSIAN.equals(language) ? this.titleRu : this.titleEn;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    @Override
    public String toString() {
        return "Category [id=" + id + ", slug=" + slug + ", titleEn=" + titleEn + ", titleRu=" + titleRu + "]";
    }

}
