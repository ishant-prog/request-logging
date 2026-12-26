package com.ishant.requestlogging.service;

import com.ishant.requestlogging.exception.ProductNotFoundException;
import com.ishant.requestlogging.model.Product;
import com.ishant.requestlogging.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/** Business logic. Uses DEBUG for routine detail and INFO for important business events. */
@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    public List<Product> getAll() {
        log.debug("Fetching all products");
        return repository.findAll();
    }

    public Product getById(Long id) {
        log.debug("Looking up product id={}", id);
        return repository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }

    public Product create(Product product) {
        product.setId(null);
        Product saved = repository.save(product);
        log.info("Created product id={}", saved.getId());   // id only: user text is not written to logs
        return saved;
    }

    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw new ProductNotFoundException(id);
        }
        repository.deleteById(id);
        log.info("Deleted product id={}", id);
    }
}
