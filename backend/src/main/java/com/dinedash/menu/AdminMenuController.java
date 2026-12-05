package com.dinedash.menu;

import com.dinedash.menu.MenuController.CounterResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Admin-only (enforced in SecurityConfig for /api/admin/**). */
@RestController
@RequestMapping("/api/admin")
public class AdminMenuController {

    public record CounterRequest(@NotBlank @Size(max = 100) String name, Boolean active) {
    }

    public record MenuItemRequest(
            @NotNull Long counterId,
            @NotBlank @Size(max = 120) String name,
            @NotNull @DecimalMin("0.00") @DecimalMax("999999.99") @Digits(integer = 6, fraction = 2) BigDecimal price,
            Boolean available,
            // Rendered as an <img src>, so only plain http(s) links are accepted. Null keeps the current photo, "" clears it.
            @Size(max = 500) @Pattern(regexp = "^(https?://\\S+)?$", message = "must be an http(s) URL") String imageUrl) {
    }

    /** Admin view includes unavailable items, unlike GET /api/menu. */
    public record AdminMenuItemResponse(Long id, Long counterId, String name, BigDecimal price, boolean available, String imageUrl) {
        static AdminMenuItemResponse of(MenuItem m) {
            return new AdminMenuItemResponse(m.getId(), m.getCounterId(), m.getName(), m.getPrice(), m.isAvailable(), m.getImageUrl());
        }
    }

    private final FoodCounterRepository counters;
    private final MenuItemRepository items;

    public AdminMenuController(FoodCounterRepository counters, MenuItemRepository items) {
        this.counters = counters;
        this.items = items;
    }

    @PostMapping("/counters")
    @ResponseStatus(HttpStatus.CREATED)
    public CounterResponse createCounter(@Valid @RequestBody CounterRequest request) {
        FoodCounter counter = new FoodCounter(request.name().trim());
        if (request.active() != null) {
            counter.setActive(request.active());
        }
        return CounterResponse.of(counters.save(counter));
    }

    @PutMapping("/counters/{id}")
    @Transactional
    public CounterResponse updateCounter(@PathVariable long id, @Valid @RequestBody CounterRequest request) {
        FoodCounter counter = counters.findById(id).orElseThrow(() -> notFound("Counter"));
        counter.setName(request.name().trim());
        if (request.active() != null) {
            counter.setActive(request.active());
        }
        return CounterResponse.of(counter);
    }

    @GetMapping("/menu-items")
    public List<AdminMenuItemResponse> listItems() {
        return items.findAll().stream().map(AdminMenuItemResponse::of).toList();
    }

    @PostMapping("/menu-items")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminMenuItemResponse createItem(@Valid @RequestBody MenuItemRequest request) {
        requireCounter(request.counterId());
        MenuItem item = new MenuItem(request.counterId(), request.name().trim(), request.price());
        if (request.available() != null) {
            item.setAvailable(request.available());
        }
        if (request.imageUrl() != null) {
            item.setImageUrl(request.imageUrl());
        }
        return AdminMenuItemResponse.of(items.save(item));
    }

    /** Price changes only affect new orders; existing orders keep their unit_price snapshot. */
    @PutMapping("/menu-items/{id}")
    @Transactional
    public AdminMenuItemResponse updateItem(@PathVariable long id, @Valid @RequestBody MenuItemRequest request) {
        MenuItem item = items.findById(id).orElseThrow(() -> notFound("Menu item"));
        if (!item.getCounterId().equals(request.counterId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Moving an item to another counter is not supported");
        }
        item.setName(request.name().trim());
        item.setPrice(request.price());
        if (request.available() != null) {
            item.setAvailable(request.available());
        }
        if (request.imageUrl() != null) {
            item.setImageUrl(request.imageUrl());
        }
        return AdminMenuItemResponse.of(item);
    }

    private void requireCounter(Long id) {
        if (!counters.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown counter " + id);
        }
    }

    private static ResponseStatusException notFound(String what) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, what + " not found");
    }
}
