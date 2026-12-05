package com.dinedash.menu;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only menu for any logged-in user (students, billing POS, counters). */
@RestController
@RequestMapping("/api")
public class MenuController {

    public record CounterResponse(Long id, String name, boolean active) {
        static CounterResponse of(FoodCounter c) {
            return new CounterResponse(c.getId(), c.getName(), c.isActive());
        }
    }

    public record MenuItemResponse(Long id, String name, BigDecimal price, boolean available,
                                   Long counterId, String counterName, String imageUrl) {
        static MenuItemResponse of(MenuItem m, String counterName) {
            return new MenuItemResponse(m.getId(), m.getName(), m.getPrice(), m.isAvailable(), m.getCounterId(), counterName, m.getImageUrl());
        }
    }

    private final FoodCounterRepository counters;
    private final MenuItemRepository items;

    public MenuController(FoodCounterRepository counters, MenuItemRepository items) {
        this.counters = counters;
        this.items = items;
    }

    @GetMapping("/counters")
    public List<CounterResponse> counters() {
        return counters.findAll().stream().map(CounterResponse::of).toList();
    }

    @GetMapping("/menu")
    public List<MenuItemResponse> menu() {
        Map<Long, String> names = counters.findAll().stream()
                .collect(Collectors.toMap(FoodCounter::getId, FoodCounter::getName));
        return items.findOrderable().stream().map(m -> MenuItemResponse.of(m, names.get(m.getCounterId()))).toList();
    }
}
