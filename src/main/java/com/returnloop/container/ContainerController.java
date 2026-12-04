package com.returnloop.container;

import com.returnloop.container.dto.ConditionActionRequest;
import com.returnloop.container.dto.ContainerCreateRequest;
import com.returnloop.container.dto.ContainerResponse;
import com.returnloop.container.dto.ContainerUpdateRequest;
import com.returnloop.container.entity.ContainerStatus;
import com.returnloop.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/containers")
@Tag(name = "Containers")
public class ContainerController {

    private final ContainerService containerService;

    public ContainerController(ContainerService containerService) {
        this.containerService = containerService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ContainerResponse create(@Valid @RequestBody ContainerCreateRequest request) {
        return containerService.create(request);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SELLER')")
    public List<ContainerResponse> findAll(
            @RequestParam(required = false) ContainerStatus status,
            @RequestParam(required = false) Long partnerId) {
        return containerService.findAll(status, partnerId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ContainerResponse findById(@PathVariable Long id) {
        return containerService.findById(id);
    }

    @GetMapping("/qr/{uuid}")
    @PreAuthorize("isAuthenticated()")
    public ContainerResponse findByQrUuid(@PathVariable UUID uuid) {
        return containerService.findByQrUuid(uuid);
    }

    @GetMapping(value = "/{id}/qr-image", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> qrImage(@PathVariable Long id) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(containerService.qrImage(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ContainerResponse update(@PathVariable Long id, @Valid @RequestBody ContainerUpdateRequest request) {
        return containerService.update(id, request);
    }

    @PutMapping("/{id}/condition")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public ContainerResponse applyConditionAction(
            @PathVariable Long id, @Valid @RequestBody ConditionActionRequest request,
            @AuthenticationPrincipal UserPrincipal actor) {
        return containerService.applyConditionAction(id, request.action(), actor);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void retire(@PathVariable Long id) {
        containerService.retire(id);
    }
}
