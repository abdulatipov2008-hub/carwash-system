package ru.ithub.app;

import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.*;

@RestController
@RequestMapping("/washes")
public class WashController {
    record Wash(long id, long driverId, String carNumber, String program, int price, boolean finished) {}
    record Input(Long driverId, String carNumber, String program, Integer price, boolean finished) {}
    private static final Logger log = LoggerFactory.getLogger(WashController.class);
    private static final RowMapper<Wash> ROW = (r,n) -> new Wash(r.getLong("id"), r.getLong("driver_id"),
        r.getString("car_number"),r.getString("program"),r.getInt("price"),r.getBoolean("finished"));
    private final JdbcTemplate db;
    private final WashCache cache;
    private final ObjectMapper json;
    private final RestClient people, notifications;

    public WashController(JdbcTemplate db, WashCache cache, ObjectMapper json,
        @Value("${people.url}") String drivers, @Value("${notify.url}") String notify) {
        this.db=db;
        this.cache=cache;
        this.json=json;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        people=RestClient.builder().baseUrl(drivers).requestFactory(factory).build();
        notifications=RestClient.builder().baseUrl(notify).requestFactory(factory).build();
    }

    @GetMapping(produces=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> all() throws Exception {
        String data=null;
        try { data=cache.get(); } catch (RuntimeException ex) { log.warn("Ошибка чтения кэша"); }
        if (data!=null) return ResponseEntity.ok().header("X-Cache","HIT").body(data);
        data=json.writeValueAsString(db.query("SELECT * FROM washes ORDER BY id",ROW));
        try { cache.put(data); } catch (RuntimeException ex) { log.warn("Ошибка записи кэша"); }
        return ResponseEntity.ok().header("X-Cache","MISS").body(data);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Wash> get(@PathVariable long id) {
        return ResponseEntity.of(db.query("SELECT * FROM washes WHERE id=?",ROW,id).stream().findFirst());
    }

    private ResponseEntity<?> validate(Input in) {
        if (in.driverId()==null || in.driverId()<1 || in.price()==null || in.price()<0 ||
            in.carNumber()==null || in.carNumber().isBlank() || in.carNumber().length()>20 ||
            in.program()==null || in.program().isBlank() || in.program().length()>100)
            return ResponseEntity.badRequest().body(Map.of("error","Проверьте водителя, госномер, программу и цену"));
        try {
            people.get().uri("/drivers/{id}",in.driverId()).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ex) {
            return ResponseEntity.badRequest().body(Map.of("error","водитель не найден: "+in.driverId()));
        } catch (RestClientException ex) {
            return ResponseEntity.status(503).body(Map.of("error","drivers-service недоступен"));
        }
        return null;
    }

    private void invalidate() {
        try { cache.clear(); } catch (RuntimeException ex) { log.warn("Не удалось сбросить кэш"); }
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody Input in) {
        var error=validate(in);
        if (error!=null) return error;
        var key=new GeneratedKeyHolder();
        db.update(con -> {
            var ps=con.prepareStatement(
                "INSERT INTO washes(driver_id,car_number,program,price,finished) VALUES (?,?,?,?,?)",
                new String[]{"id"});
            ps.setLong(1,in.driverId());
            ps.setString(2,in.carNumber());
            ps.setString(3,in.program());
            ps.setInt(4,in.price());
            ps.setBoolean(5,in.finished());
            return ps;
        },key);
        long id=key.getKey().longValue();
        invalidate();
        try {
            String message="Новая запись — мойка #"+id+" "+in.carNumber()+" (водитель id="+in.driverId()+")";
            notifications.post().uri("/notify").body(Map.of("message",message)).retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            log.warn("Уведомление о мойке #{} не отправлено", id);
        }
        return ResponseEntity.status(201).body(new Wash(id,in.driverId(),in.carNumber(),in.program(),in.price(),in.finished()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable long id,@RequestBody Input in) {
        var error=validate(in);
        if (error!=null) return error;
        int n=db.update("UPDATE washes SET driver_id=?,car_number=?,program=?,price=?,finished=? WHERE id=?",
            in.driverId(),in.carNumber(),in.program(),in.price(),in.finished(),id);
        if (n==0) return ResponseEntity.notFound().build();
        invalidate();
        return get(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        if (db.update("DELETE FROM washes WHERE id=?",id)==0) return ResponseEntity.notFound().build();
        invalidate();
        return ResponseEntity.noContent().build();
    }
}
