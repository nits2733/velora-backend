package com.velora.backend.entity.portfolio;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.util.ArrayList;
import java.util.List;
import lombok.Setter;

@Entity
@Table(name = "categories")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_group", nullable = false)
    private ServiceGroup serviceGroup;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    /** Cloudinary public id of {@link #imageUrl}; null for legacy / external images, which are never destroyed. */
    @Column(name = "image_public_id", length = 500)
    private String imagePublicId;

    /** A hidden category disappears from the customer app (with its subcategories and designs) but is kept. */
    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    /** Order in the customer app: lower first, categories without one follow, by name. */
    @Column(name = "display_order")
    private Integer displayOrder;

    /** Icon name for the customer app (a Feather icon name); the app falls back to a default when it is unknown. */
    @Column(length = 40)
    private String icon;

    /** One-line, outcome-led pitch shown on the service tile. */
    @Column(length = 300)
    private String blurb;

    /** What the service covers, in plain words. */
    @Column(length = 300)
    private String scope;

    /** The chip this service is grouped under when browsing, e.g. "Painting & Finishes". */
    @Column(name = "browse_group", length = 60)
    private String browseGroup;

    /** Typical jobs customers ask for, shown as small tags. */
    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "category_typical_jobs", joinColumns = @JoinColumn(name = "category_id"))
    @OrderColumn(name = "sort_order")
    @Column(name = "job", length = 80)
    private List<String> typicalJobs = new ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Category parent;

    @OneToMany(mappedBy = "parent")
    @OrderBy("name ASC")
    @Builder.Default
    private List<Category> subcategories = new ArrayList<>();

    public Category getRoot() {
        return parent != null ? parent : this;
    }
}
