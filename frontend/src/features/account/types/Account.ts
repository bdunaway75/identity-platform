export type Provider = "INTERNAL" | "GOOGLE";

export interface AccountName {
  firstName: string;
  lastName: string;
}

export interface Account extends AccountName {
  email: string;
  provider: Provider;
}

export type SignInChange =
  | { provider: "GOOGLE"; currentPassword: string }
  | { provider: "INTERNAL"; password: string; confirmPassword: string };
