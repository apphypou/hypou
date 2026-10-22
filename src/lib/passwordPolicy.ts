export const MIN_PASSWORD_LENGTH = 12;

export function passwordValidationError(password: string): string | null {
  if (password.length < MIN_PASSWORD_LENGTH) return `Senha deve ter no mínimo ${MIN_PASSWORD_LENGTH} caracteres`;
  if (!/[a-zA-Z]/.test(password) || !/[0-9]/.test(password)) return "Senha deve conter letras e números";
  return null;
}
