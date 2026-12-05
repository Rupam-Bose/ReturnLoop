package com.returnloop.catalog;

import com.returnloop.catalog.dto.ContainerTypeRequest;
import com.returnloop.catalog.dto.ContainerTypeResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/container-types")
@Tag(name = "Container Types")
public class ContainerTypeController {

    private final ContainerTypeService containerTypeService;

    public ContainerTypeController(ContainerTypeService containerTypeService) {
        this.containerTypeService = containerTypeService;
    }

    @GetMapping
    public List<ContainerTypeResponse> findAll() {
        return containerTypeService.findAll();
    }

    @GetMapping("/{id}")
    public ContainerTypeResponse findById(@PathVariable Long id) {
        return containerTypeService.findById(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ContainerTypeResponse> create(@Valid @RequestBody ContainerTypeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(containerTypeService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ContainerTypeResponse update(@PathVariable Long id,
                                        @Valid @RequestBody ContainerTypeRequest request) {
        return containerTypeService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        containerTypeService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
