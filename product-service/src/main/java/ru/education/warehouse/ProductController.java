package ru.education.warehouse;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
@RequestMapping("/api/products")
public class ProductController {
  private final JdbcTemplate db;
  public ProductController(JdbcTemplate db) { this.db = db; }

  public record ProductInput(String sku, String name, String description, String unit, BigDecimal price) {}
  private Map<String,Object> find(long id) {
    return db.queryForList("SELECT * FROM products WHERE id=?", id).stream().findFirst()
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Товар не найден"));
  }

  @GetMapping public List<Map<String,Object>> all() {
    return db.queryForList("SELECT * FROM products ORDER BY id");
  }
  @GetMapping("/{id}") public Map<String,Object> one(@PathVariable long id) { return find(id); }

  @PostMapping @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> create(@RequestBody ProductInput p) {
    validate(p);
    try {
      Long id = db.queryForObject(
        "INSERT INTO products(sku,name,description,unit,price) VALUES(?,?,?,?,?) RETURNING id",
        Long.class, p.sku().trim(), p.name().trim(), p.description(), unit(p.unit()), p.price());
      return find(id);
    } catch (DuplicateKeyException e) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Артикул SKU уже существует");
    }
  }

  @PutMapping("/{id}") public Map<String,Object> update(@PathVariable long id, @RequestBody ProductInput p) {
    validate(p); find(id);
    try {
      db.update("UPDATE products SET sku=?,name=?,description=?,unit=?,price=? WHERE id=?",
        p.sku().trim(), p.name().trim(), p.description(), unit(p.unit()), p.price(), id);
      return find(id);
    } catch (DuplicateKeyException e) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Артикул SKU уже существует");
    }
  }

  @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable long id) {
    find(id);
    try { db.update("DELETE FROM products WHERE id=?", id); }
    catch (org.springframework.dao.DataIntegrityViolationException e) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Нельзя удалить товар: по нему уже есть складские движения");
    }
  }

  private void validate(ProductInput p) {
    if (p == null || p.sku() == null || p.sku().isBlank() || p.name() == null || p.name().isBlank()
        || p.price() == null || p.price().signum() < 0)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Нужны SKU, название и цена не меньше нуля");
  }
  private String unit(String u) { return u == null || u.isBlank() ? "шт" : u.trim(); }
}
