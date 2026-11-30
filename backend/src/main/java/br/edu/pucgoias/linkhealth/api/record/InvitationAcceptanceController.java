package br.edu.pucgoias.linkhealth.api.record;

import br.edu.pucgoias.linkhealth.service.InvitationAcceptanceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me/invitation-acceptances")
public class InvitationAcceptanceController {
    private final InvitationAcceptanceService service;
    public InvitationAcceptanceController(InvitationAcceptanceService service) { this.service=service; }
    public record Acknowledgements(@NotNull @Size(min=1,max=100) List<@NotNull UUID> ids) {}
    public record Result(int acknowledged) {}
    @GetMapping public InvitationAcceptanceService.Inbox inbox() { return service.inbox(); }
    @PostMapping("/acknowledgements") public Result acknowledge(@Valid @RequestBody Acknowledgements request) {
        return new Result(service.acknowledge(request.ids()));
    }
}
