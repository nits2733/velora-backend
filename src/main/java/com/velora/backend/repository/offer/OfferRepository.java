package com.velora.backend.repository.offer;

import com.velora.backend.entity.offer.Offer;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface OfferRepository extends JpaRepository<Offer, Long>, JpaSpecificationExecutor<Offer> {

    boolean existsByImagePublicId(String imagePublicId);
}
