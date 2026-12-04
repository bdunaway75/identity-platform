export interface PlatformUserTierDto {
    name: string;
    active: boolean;
    price: number;
    description: string | null;
    tierOrder: number;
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
        price: 0,
        description: "",
        tierOrder: 0,
        allowedNumberOfRegisteredClients: 0,
        allowedNumberOfGlobalUsers: 0,
        allowedNumberOfGlobalScopes: 0,
        allowedNumberOfGlobalAuthorities: 0,
    };
}