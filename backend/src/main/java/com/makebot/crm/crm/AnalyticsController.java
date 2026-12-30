package com.makebot.crm.crm;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/dashboard")
@PreAuthorize("hasAnyRole('ADMIN','STAFF','VIEWER')")
@Tag(name="Executive analytics")
public class AnalyticsController {
    private final AnalyticsService service;
    public AnalyticsController(AnalyticsService service){this.service=service;}

    @GetMapping("/leads")
    @Operation(summary="Active pipeline contacts created within the last 360 days")
    public Object leads(){
        return service.leads();
    }

    @GetMapping("/analytics")
    @Operation(summary="Cross-filter contact metrics and assigned work")
    public Object analytics(@ParameterObject AnalyticsService.Slicers filters,Authentication auth){
        return service.dashboard(filters,auth);
    }

    @GetMapping("/drill/{type}")
    @Operation(summary="Page through the same dashboard cohort or retrieve its matching IDs")
    public Object drill(@PathVariable String type,@ParameterObject AnalyticsService.Slicers filters,
                        @RequestParam Map<String,String> params,@RequestParam(defaultValue="false") boolean ids){
        return service.drill(type,filters,params,ids);
    }
}

