package com.dinedash.menu;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FoodCounterRepository extends JpaRepository<FoodCounter, Long> {
}
