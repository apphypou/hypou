export const MAX_STOCK = 9999;
export type ItemQuantities = Record<string, number>;
export const validQuantity = (value: number, min = 1) => Number.isSafeInteger(value) && value >= min && value <= MAX_STOCK;
export const availableStock = (item: { available_quantity?: number; stock_quantity?: number; reserved_quantity?: number }) =>
  Math.max(0, item.available_quantity ?? (item.stock_quantity ?? 1) - (item.reserved_quantity ?? 0));
export const quantityLabel = (quantity: number) => `${quantity} ${quantity === 1 ? "unidade" : "unidades"}`;
export const tradeItemLabel = (item: { name: string; quantity?: number }) => (item.quantity ?? 1) > 1 ? `${item.quantity} × ${item.name}` : item.name;
