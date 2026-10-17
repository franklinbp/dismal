import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import { vi } from "vitest";
import ProductsPage from "../page";
const { fetchMock, router, guard } = vi.hoisted(() => ({ fetchMock: vi.fn(), router: { push: vi.fn() }, guard: { user: { email: "admin@example.com" }, allowed: true } }));
vi.mock("@/lib/api", () => ({ apiFetch: fetchMock }));
vi.mock("@/components/admin/useAdminGuard", () => ({ useAdminGuard: () => guard }));
vi.mock("next/navigation", () => ({ useRouter: () => router }));
vi.mock("@/components/admin/AdminHeader", () => ({ default: () => <div /> }));
const product = { id: "product-1", name: "Taladro", price: 20, ecFinalPrice: 20, ecDistributorPrice: 15, physicalProduct: true };
beforeEach(() => {
  fetchMock.mockReset();
  fetchMock.mockImplementation(async (url: string, options?: RequestInit) => {
    if (options?.method === "POST" || options?.method === "PUT") return { ...product, ...JSON.parse(String(options.body)) };
    return url.includes("/store/products") ? [product] : [];
  });
  vi.spyOn(window, "confirm").mockReturnValue(true);
  window.requestAnimationFrame = (callback) => { callback(0); return 0; };
  Element.prototype.scrollIntoView = vi.fn();
});

afterEach(() => vi.restoreAllMocks());

it("creates a product with only public and distributor prices without reloading endlessly", async () => {
  render(<ProductsPage />);
  await screen.findByText("Taladro");
  fireEvent.click(screen.getByRole("button", { name: "Nuevo producto" }));
  fireEvent.change(screen.getByLabelText("Nombre del producto"), { target: { value: "Impresora" } });
  fireEvent.change(screen.getByLabelText("Precio al público"), { target: { value: "25" } });
  fireEvent.change(screen.getByLabelText("Precio distribuidor"), { target: { value: "18" } });
  fireEvent.click(screen.getByRole("button", { name: "Crear producto" }));
  await waitFor(() => expect(fetchMock.mock.calls.some(([, options]) => options?.method === "POST")).toBe(true));
  const [, request] = fetchMock.mock.calls.find(([, options]) => options?.method === "POST")!;
  const payload = JSON.parse(request.body);
  expect(payload).toMatchObject({ name: "Impresora", ecFinalPrice: 25, ecDistributorPrice: 18, serialTracked: true, stockQuantity: 0 });
  expect(payload).not.toHaveProperty("peFinalPrice");
  expect(payload).not.toHaveProperty("peDistributorPrice");
  await screen.findByText("Producto creado.");
  expect(fetchMock.mock.calls.filter(([url]) => url.endsWith("/store/products")).length).toBeLessThanOrEqual(3);
});

it("edits and deletes the selected product using the normal deletion endpoint", async () => {
  render(<ProductsPage />);
  fireEvent.click(await screen.findByText("Taladro"));
  fireEvent.change(screen.getByLabelText("Nombre del producto"), { target: { value: "Taladro actualizado" } });
  fireEvent.click(screen.getByRole("button", { name: "Guardar cambios" }));
  await screen.findByText("Producto actualizado.");
  expect(fetchMock).toHaveBeenCalledWith("/api/backend/api/v1/store/products/product-1", expect.objectContaining({ method: "PUT" }));
  fireEvent.click(screen.getByRole("button", { name: "Eliminar" }));
  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith("/api/backend/api/v1/store/product/product-1", { method: "DELETE" }));
  expect(fetchMock.mock.calls.some(([url]) => url.includes("force=true"))).toBe(false);
});
