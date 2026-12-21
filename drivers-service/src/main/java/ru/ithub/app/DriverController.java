package ru.ithub.app;

import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/drivers")
public class DriverController {
    record Input(String fullName, String phone) {
        boolean valid() {
            return fullName != null && !fullName.isBlank() && fullName.length() <= 160
                && phone != null && !phone.isBlank() && phone.length() <= 32;
        }
    }
    record Driver(long id, String fullName, String phone) {}
    private static final RowMapper<Driver> ROW = (rs,n) ->
        new Driver(rs.getLong("id"), rs.getString("full_name"), rs.getString("phone"));
    private final JdbcTemplate db;
    public DriverController(JdbcTemplate db) { this.db = db; }

    @GetMapping
    public List<Driver> list() { return db.query("SELECT * FROM drivers ORDER BY id", ROW); }

    @GetMapping("/{id}")
    public ResponseEntity<Driver> get(@PathVariable long id) {
        return ResponseEntity.of(db.query("SELECT * FROM drivers WHERE id=?", ROW, id).stream().findFirst());
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody Input in) {
        if (!in.valid()) return invalid();
        var key = new GeneratedKeyHolder();
        db.update(con -> {
            var ps = con.prepareStatement("INSERT INTO drivers(full_name,phone) VALUES (?,?)", new String[]{"id"});
            ps.setString(1,in.fullName().strip());
            ps.setString(2,in.phone().strip());
            return ps;
        },key);
        return ResponseEntity.status(201).body(new Driver(key.getKey().longValue(),in.fullName().strip(),in.phone().strip()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable long id, @RequestBody Input in) {
        if (!in.valid()) return invalid();
        int count = db.update("UPDATE drivers SET full_name=?,phone=? WHERE id=?", in.fullName().strip(), in.phone().strip(), id);
        return count == 0 ? ResponseEntity.notFound().build() : get(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        return db.update("DELETE FROM drivers WHERE id=?",id) == 0
            ? ResponseEntity.notFound().build() : ResponseEntity.noContent().build();
    }

    private ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Map.of("error","Укажите ФИО и телефон"));
    }
}
