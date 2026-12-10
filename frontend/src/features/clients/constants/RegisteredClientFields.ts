import type {
    RegisteredClientClientSettings,
    RegisteredClientTokenSettings,
} from "../types/RegisteredClientDto";

export type RegisteredClientFieldInfoKey =
    | "clientName"
    | "clientOrigin"
    | "clientAuthenticationMethods"
    | "authorizationGrantTypes"
    | "authorities"
    | "roles"
    | "scopes"
    | "redirectUris"
    | "postLogoutRedirectUris"
    | keyof RegisteredClientClientSettings
    | keyof RegisteredClientTokenSettings;
