package ru.education.warehouse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
@RequestMapping("/api/orders")
public class OrderController {
  private final JdbcTemplate db;
  private final RestClient products;
  private final RestClient inventory;
  public OrderController(JdbcTemplate db,
      @Value("${services.products}") String productUrl,
      @Value("${services.inventory}") String inventoryUrl) {
    this.db = db;
    this.products = RestClient.builder().baseUrl(productUrl).build();
    this.inventory = RestClient.builder().baseUrl(inventoryUrl).build();
  }
  public record OrderInput(Long productId, Integer quantity, String recipient, String comment) {}

  @GetMapping public List<Map<String,Object>> all() {
    return db.queryForList("SELECT id, product_id AS \"productId\", quantity, recipient, comment, status, created_at AS \"createdAt\" FROM stock_orders ORDER BY id DESC");
  }

  @PostMapping @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> create(@RequestBody OrderInput o) {
    if (o == null || o.productId() == null || o.productId() <= 0 || o.quantity() == null || o.quantity() <= 0
        || o.recipient() == null || o.recipient().isBlank())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите productId, положительное количество и получателя");
    try {
      products.get().uri("/api/products/{id}", o.productId()).retrieve().toBodilessEntity();
    } catch (RestClientResponseException e) {
      throw new ResponseStatusException(e.getStatusCode().is4xxClientError() ? HttpStatus.BAD_REQUEST : HttpStatus.BAD_GATEWAY,
        "Не удалось подтвердить товар в каталоге");
    } catch (Exception e) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Сервис каталога недоступен");
    }

    try {
      inventory.post().uri("/api/stock/issues")
        .contentType(MediaType.APPLICATION_JSON)
        .body(Map.of("productId", o.productId(), "quantity", o.quantity(),
          "comment", "Расходный документ: " + o.recipient()))
        .retrieve().toBodilessEntity();
    } catch (RestClientResponseException e) {
      if (e.getStatusCode().value() == 409)
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Недостаточно товара на складе");
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Ошибка складского сервиса");
    } catch (Exception e) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Складской сервис недоступен");
    }

    Long id = db.queryForObject(
      "INSERT INTO stock_orders(product_id,quantity,recipient,comment) VALUES(?,?,?,?) RETURNING id",
      Long.class, o.productId(), o.quantity(), o.recipient().trim(), o.comment());
    return db.queryForList("SELECT id, product_id AS \"productId\", quantity, recipient, comment, status, created_at AS \"createdAt\" FROM stock_orders WHERE id=?", id).get(0);
  }
}
