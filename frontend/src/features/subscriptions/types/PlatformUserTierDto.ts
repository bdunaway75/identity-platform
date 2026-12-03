export interface PlatformUserTierDto {
    name: string;
    active: boolean;
    baseTier: boolean;
    price: number;
    description: string | null;
    allowedNumberOfRegisteredClients: number;
    allowedNumberOfGlobalUsers: number;
    allowedNumberOfGlobalScopes: number;
    allowedNumberOfGlobalAuthorities: number;
}

export interface PlatformUserTierResponse extends PlatformUserTierDto {
    id: string;
    stripePriceId: string | null;
}
export function createPlatformUserTier(): PlatformUserTierDto {
    return {
        name: "",
        active: true,
        baseTier: false,
        price: 0,
        description: "",
        allowedNumberOfRegisteredClients: 0,
        allowedNumberOfGlobalUsers: 0,
        allowedNumberOfGlobalScopes: 0,
        allowedNumberOfGlobalAuthorities: 0,
    };
}