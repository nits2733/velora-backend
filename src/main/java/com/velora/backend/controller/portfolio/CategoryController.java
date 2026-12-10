package com.velora.backend.controller.portfolio;

import com.velora.backend.dto.portfolio.CategoryResponse;
import com.velora.backend.dto.portfolio.CategoryReassignResponse;
import com.velora.backend.dto.portfolio.CreateCategoryRequest;
import com.velora.backend.dto.portfolio.PatchCategoryRequest;
import com.velora.backend.dto.portfolio.ReassignCategoryRequest;

import com.velora.backend.dto.portfolio.UpdateCategoryImageRequest;
import com.velora.backend.dto.portfolio.UpdateCategoryRequest;
import com.velora.backend.entity.user.Role;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.portfolio.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
@Tag(name = "Categories", description = "Service categories and subcategories (public read; create/update/delete/image by admin)")
public class CategoryController {

    private final CategoryService categoryService;

    @GetMapping
    @Operation(summary = "The service catalogue in display order, with how each is presented (icon, blurb, scope, typical "
            + "jobs, browse group). Public; customers get only categories that are switched on. includeInactive=true "
            + "also returns hidden ones, for an admin only")
    public ResponseEntity<List<CategoryResponse>> getAll(
            @RequestParam(defaultValue = "false") boolean includeInactive,
            @AuthenticationPrincipal UserPrincipal principal) {
        boolean admin = principal != null && principal.getRole() == Role.ADMIN;
        return ResponseEntity.ok(categoryService.getAllCategories(includeInactive && admin));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a category or subcategory (admin only)")
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CreateCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(categoryService.createCategory(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a category (admin only)")
    public ResponseEntity<CategoryResponse> update(@PathVariable Long id,
                                                   @Valid @RequestBody UpdateCategoryRequest request) {
        return ResponseEntity.ok(categoryService.updateCategory(id, request));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Partially update a category (admin only): omitted fields stay as they are; send an empty "
            + "string to clear an optional text field. PUT remains the full replacement")
    public ResponseEntity<CategoryResponse> patch(@PathVariable Long id,
                                                  @Valid @RequestBody PatchCategoryRequest request) {
        return ResponseEntity.ok(categoryService.patchCategory(id, request));
    }

    @PostMapping("/{id}/reassign")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Move all portfolio items of this category into another one, optionally deleting this "
            + "category afterwards, atomically (admin only). 400 same/incompatible target, 404 unknown category, "
            + "409 hidden target or deletion blocked by subcategories/bookings (nothing is moved then)")
    public ResponseEntity<CategoryReassignResponse> reassign(@PathVariable Long id,
                                                             @Valid @RequestBody ReassignCategoryRequest request) {
        return ResponseEntity.ok(categoryService.reassignPortfolio(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete an unused leaf category (admin only)")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        categoryService.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/image")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Set a category's image (admin only) - imageUrl is a Cloudinary URL "
            + "obtained beforehand via POST /api/media/upload")
    public ResponseEntity<CategoryResponse> updateImage(@PathVariable Long id,
                                                          @Valid @RequestBody UpdateCategoryImageRequest request) {
        return ResponseEntity.ok(categoryService.updateImage(id, request.imageUrl(), request.publicId()));
    }
}
