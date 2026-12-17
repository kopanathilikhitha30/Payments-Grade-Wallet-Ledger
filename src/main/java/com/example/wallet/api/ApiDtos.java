package com.example.wallet.api;
import jakarta.validation.constraints.*;
public final class ApiDtos {
 private ApiDtos() {}
 public record CreateUser(@NotBlank String name,@Email @NotBlank String email,@NotBlank String phone) {}
 public record CreateWallet(@NotBlank String name) {}
 public record Money(@Positive long amount,String note) {}
 public record PeerTransfer(@Positive long fromWalletId,@Positive long toWalletId,@Positive long amount,String note) {}
 public record AskStatement(@NotBlank String question) {}
 public record ApiError(String code,String message) {}
}
