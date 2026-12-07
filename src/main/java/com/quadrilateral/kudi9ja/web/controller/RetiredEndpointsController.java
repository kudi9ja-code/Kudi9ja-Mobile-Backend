package com.quadrilateral.kudi9ja.web.controller;

import io.swagger.v3.oas.annotations.Hidden;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Two reads kept only for copies of the mobile app installed before these
 * products were removed.
 *
 * <p>Those copies ask for both lists in the same request batch as the balance,
 * the loans and the notifications, so a missing route would fail the whole
 * refresh. Each answers with an empty list and holds nothing. Remove this once
 * every installed app is past the version that stopped asking.
 */
@Hidden
@RestController
public class RetiredEndpointsController {

    @GetMapping("/api/v1/savings/plans")
    public List<Object> plans() {
        return List.of();
    }

    @GetMapping("/api/v1/circles")
    public List<Object> circles() {
        return List.of();
    }
}
