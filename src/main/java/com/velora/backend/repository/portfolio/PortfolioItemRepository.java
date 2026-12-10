package com.velora.backend.repository.portfolio;

import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;

/**
 * Every list-returning finder below loads the category, owner (with their profile - the inverse one-to-one on
 * User is always loaded eagerly) and the interior-design satellite in the same query. Cards read all of them;
 * without the graph each row cost several extra round trips. The gallery and style tags are collections and are
 * batch-fetched (see {@code hibernate.default_batch_fetch_size}).
 */
public interface PortfolioItemRepository extends JpaRepository<PortfolioItem, Long>, JpaSpecificationExecutor<PortfolioItem>,
        PortfolioStyleStats {

    @Override
    @EntityGraph(attributePaths = {"category", "professional", "professional.professionalProfile", "interiorDesignDetails"})
    Page<PortfolioItem> findAll(Specification<PortfolioItem> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"category", "professional", "professional.professionalProfile", "interiorDesignDetails"})
    List<PortfolioItem> findAll(Specification<PortfolioItem> spec, Sort sort);

    @EntityGraph(attributePaths = {"category", "professional", "professional.professionalProfile", "interiorDesignDetails"})
    List<PortfolioItem> findAllByOrderByIdDesc();

    /** Matching evidence counts finished work only: a draft is not a showcase yet. */
    long countByProfessionalIdAndStatusAndCategoryIdIn(Long professionalId, PortfolioStatus status,
                                                       Collection<Long> categoryIds);

    long countByProfessionalIdAndStatusAndStyleTagsTagIgnoreCase(Long professionalId, PortfolioStatus status,
                                                                 String tag);

    List<PortfolioItem> findByProfessionalIdAndStatus(Long professionalId, PortfolioStatus status);

    boolean existsByCategoryId(Long categoryId);

    List<PortfolioItem> findByCategoryId(Long categoryId);

    boolean existsByCoverImagePublicId(String coverImagePublicId);

    /** Any gallery image with this Cloudinary public id (shared-asset check). */
    boolean existsByImagesImagePublicId(String imagePublicId);

    List<PortfolioItem> findByProfessionalId(Long professionalId);
}
