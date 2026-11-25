package com.simpleshop.controller;

import com.simpleshop.common.Result;
import com.simpleshop.common.UserContext;
import com.simpleshop.entity.UserAddress;
import com.simpleshop.service.AddressService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/addresses")
public class AddressController {

    private final AddressService addressService;

    public AddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @GetMapping
    public Result<List<UserAddress>> list() {
        return Result.ok(addressService.list(UserContext.userId()));
    }

    @PostMapping
    public Result<UserAddress> create(@RequestBody AddressService.AddressForm form) {
        return Result.ok(addressService.create(UserContext.userId(), form));
    }

    @PutMapping("/{id}")
    public Result<UserAddress> update(@PathVariable Long id, @RequestBody AddressService.AddressForm form) {
        return Result.ok(addressService.update(UserContext.userId(), id, form));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        addressService.delete(UserContext.userId(), id);
        return Result.ok();
    }

    @PutMapping("/{id}/default")
    public Result<Void> setDefault(@PathVariable Long id) {
        addressService.setDefault(UserContext.userId(), id);
        return Result.ok();
    }
}
