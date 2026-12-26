package com.ishant.requestlogging.repository;

import com.ishant.requestlogging.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {
}
