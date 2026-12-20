import { isAuthApiError, isAuthRetryableFetchError } from "@supabase/supabase-js";

export const MIN_PASSWORD_LENGTH = 12;

export function passwordValidationError(password: string): string | null {
  if (password.length < MIN_PASSWORD_LENGTH) return `Senha deve ter no mínimo ${MIN_PASSWORD_LENGTH} caracteres`;
  if (!/[a-zA-Z]/.test(password) || !/[0-9]/.test(password)) return "Senha deve conter letras e números";
  return null;
}

export function passwordUpdateErrorMessage(error: unknown): string | null {
  if (isAuthRetryableFetchError(error)) {
    return "Não foi possível confirmar a alteração. A senha pode já ter sido atualizada.";
  }
  if (isAuthApiError(error) && error.code === "same_password") return "Essa senha já está em uso.";
  return null;
}
