package app.queueless;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestController
class QueueApi {
    private final QueueService service;
    QueueApi(QueueService service) { this.service = service; }

    record Join(@NotBlank @Size(max=80) @Pattern(regexp="[^\\p{Cc}]+") String name,
                @Size(max=24) @Pattern(regexp="(?:|(?=(?:\\D*\\d){5,})[+0-9() .-]+)") String phone) {}

    @GetMapping(value={"/q/{code}","/t/{ticketKey}"}, produces=MediaType.TEXT_HTML_VALUE)
    ClassPathResource page() { return new ClassPathResource("queue.html"); }

    @GetMapping("/api/csrf")
    Map<String,String> csrf(CsrfToken csrf) { return Map.of("token", csrf.getToken(), "header", csrf.getHeaderName()); }

    @GetMapping("/api/queues/{code}")
    QueueInfo queue(@PathVariable String code) { return service.queue(code); }

    @PostMapping(value="/api/queues/{code}/tickets", consumes=MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    TicketView join(@PathVariable String code, @Valid @RequestBody Join input) {
        return service.join(code, input.name(), input.phone());
    }

    @GetMapping("/api/tickets/{key}")
    TicketView ticket(@PathVariable UUID key) { return service.ticket(key); }

    @DeleteMapping("/api/tickets/{key}")
    TicketView cancel(@PathVariable UUID key) { return service.cancel(key); }

    @ExceptionHandler(QueueError.class)
    ResponseEntity<?> error(QueueError ex) {
        return ResponseEntity.status(ex.status).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<?> invalid(Exception ex) {
        String message = "Invalid request.";
        if (ex instanceof MethodArgumentNotValidException validation) {
            message = validation.getBindingResult().hasFieldErrors("name")
                    ? "Enter a name of 1 to 80 characters." : "Enter a phone number of 5 or more digits, up to 24 characters.";
        }
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }
}
