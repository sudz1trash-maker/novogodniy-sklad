package ru.education.warehouse;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
@RequestMapping("/api")
public class StockController {
  private final JdbcTemplate db;
  public StockController(JdbcTemplate db) { this.db = db; }
  public record MovementInput(Long productId, Integer quantity, String comment) {}

  @GetMapping("/stock")
  public List<Map<String,Object>> all() {
    return db.queryForList("SELECT product_id AS \"productId\", quantity, updated_at AS \"updatedAt\" FROM stock_balances ORDER BY product_id");
  }
  @GetMapping("/stock/{productId}")
  public Map<String,Object> one(@PathVariable long productId) {
    return db.queryForList("SELECT product_id AS \"productId\", quantity, updated_at AS \"updatedAt\" FROM stock_balances WHERE product_id=?", productId)
      .stream().findFirst().orElse(Map.of("productId", productId, "quantity", 0));
  }
  @GetMapping("/stock/movements")
  public List<Map<String,Object>> movements() {
    return db.queryForList("SELECT id, product_id AS \"productId\", movement_type AS type, quantity, comment, created_at AS \"createdAt\" FROM stock_movements ORDER BY id DESC");
  }

  @PostMapping("/stock/receipts") @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String,Object> receipt(@RequestBody MovementInput input) {
    validate(input, false);
    db.update("INSERT INTO stock_balances(product_id,quantity) VALUES(?,0) ON CONFLICT(product_id) DO NOTHING", input.productId());
    db.update("UPDATE stock_balances SET quantity=quantity+?, updated_at=now() WHERE product_id=?", input.quantity(), input.productId());
    movement(input, "RECEIPT");
    return one(input.productId());
  }

  @PostMapping("/stock/adjustments")
  @Transactional
  public Map<String,Object> adjustment(@RequestBody MovementInput input) {
    validate(input, true);
    db.update("INSERT INTO stock_balances(product_id,quantity) VALUES(?,0) ON CONFLICT(product_id) DO NOTHING", input.productId());
    int changed = db.update("UPDATE stock_balances SET quantity=quantity+?, updated_at=now() WHERE product_id=? AND quantity+?>=0",
      input.quantity(), input.productId(), input.quantity());
    if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Корректировка приведёт к отрицательному остатку");
    movement(input, "ADJUSTMENT");
    return one(input.productId());
  }

  // Внутренний endpoint вызывается order-service при оформлении расходного документа.
  @PostMapping("/stock/issues") @Transactional
  public Map<String,Object> issue(@RequestBody MovementInput input) {
    validate(input, false);
    int changed = db.update("UPDATE stock_balances SET quantity=quantity-?, updated_at=now() WHERE product_id=? AND quantity>=?",
      input.quantity(), input.productId(), input.quantity());
    if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Недостаточно товара на складе");
    movement(input, "ISSUE");
    return one(input.productId());
  }

  private void movement(MovementInput i, String type) {
    db.update("INSERT INTO stock_movements(product_id,movement_type,quantity,comment) VALUES(?,?,?,?)",
      i.productId(), type, Math.abs(i.quantity()), i.comment());
  }
  private void validate(MovementInput i, boolean allowNegative) {
    if (i == null || i.productId() == null || i.productId() <= 0 || i.quantity() == null || i.quantity() == 0)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите productId и ненулевое количество");
    if (!allowNegative && i.quantity() < 0)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Количество должно быть положительным");
  }
}
