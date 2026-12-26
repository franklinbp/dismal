import type { StorefrontProduct } from "../types";

export function slugifyProduct(value: string): string {
  return value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 90) || "producto";
}

export function normalizeProductName(value: string): string {
  return value.replace(/\s+/g, " ").trim();
}

export function inferProductBrand(value: string): string | undefined {
  if (/\b(?:apple|iphone)\b/i.test(value)) return "Apple";
  if (/\b(?:samsung|galaxy)\b/i.test(value)) return "Samsung";
  return undefined;
}

export function inferProductCategory(name: string, platform = "", declaredCategory = ""): string {
  const text = `${name} ${platform}`;
  if (/accesorio|cargador|funda|cable|protector|aud[ií]fono/i.test(text)) return "Accesorios";
  if (/iphone|galaxy|tel[eé]fono|celular|smartphone|telefon[ií]a/i.test(text)) return "Telefonía";
  return declaredCategory.trim() || "Tecnología";
}

export function defaultProductDescription(): string {
  return "Consulta el modelo, la variante y la disponibilidad antes de comprar.";
}

export function defaultProductBenefits(): string[] {
  return ["Envío en Ecuador o retiro en local", "Soporte posventa"];
}

export function searchableProductText(product: StorefrontProduct): string {
  return [
    product.name,
    product.shortName,
    product.brand,
    product.model,
    product.color,
    product.storageCapacity,
    product.description,
    product.category,
    product.subcategory,
    product.platform,
    ...product.benefits,
    ...product.commercialTags
  ].filter(Boolean).join(" ").toLowerCase();
}
