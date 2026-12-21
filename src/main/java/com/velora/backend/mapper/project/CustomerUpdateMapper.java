package com.velora.backend.mapper.project;

import com.velora.backend.dto.project.CustomerProgressUpdateResponse;
import com.velora.backend.dto.project.CustomerUpdateResponse;
import com.velora.backend.entity.project.CustomerUpdate;
import org.springframework.stereotype.Component;

@Component
public class CustomerUpdateMapper {

    public CustomerUpdateResponse toResponse(CustomerUpdate u) {
        return new CustomerUpdateResponse(u.getId(), u.getProject().getId(), u.getUpdateDate(), u.getSummary(), u.getProgressLabel(), u.getStatus(),
                u.getPhotos().stream().map(p -> new CustomerUpdateResponse.Photo(p.getUrl(), p.getPhase())).toList(),
                u.getCreatedBy().getFullName(), u.getPublishedBy() == null ? null : u.getPublishedBy().getFullName(), u.getPublishedAt());
    }

    /** The only shape a customer receives. */
    public CustomerProgressUpdateResponse toCustomer(CustomerUpdate u) {
        return new CustomerProgressUpdateResponse(u.getId(), u.getUpdateDate(), u.getSummary(), u.getProgressLabel(), u.getPublishedAt(),
                u.getPhotos().stream().map(p -> new CustomerProgressUpdateResponse.Photo(p.getUrl(), p.getPhase())).toList());
    }
}
