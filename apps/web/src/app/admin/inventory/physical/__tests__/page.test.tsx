import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import { vi } from "vitest";
import PhysicalInventoryPage from "../page";
const { fetchMock, router, guard } = vi.hoisted(() => ({ fetchMock: vi.fn(), router: { push: vi.fn() }, guard: { user: { email: "admin@example.com" }, allowed: true } }));
vi.mock("@/lib/api", () => ({ apiFetch: fetchMock }));
vi.mock("@/components/admin/useAdminGuard", () => ({ useAdminGuard: () => guard }));
vi.mock("next/navigation", () => ({ useRouter: () => router }));
vi.mock("@/components/admin/AdminHeader", () => ({ default: () => <div>Existencias físicas</div> }));

beforeEach(() => {
  fetchMock.mockReset();
  fetchMock.mockImplementation(async (url: string) => {
    if (url.includes("/store/products")) return [{ id: "product-1", name: "Equipo", physicalProduct: true }];
    return { content: [], totalPages: 1 };
  });
});

it("registers each physical series as exactly one unit", async () => {
  render(<PhysicalInventoryPage />);
  await screen.findByRole("heading", { name: "Series de Equipo" });
  fireEvent.change(screen.getByLabelText("Números de serie"), { target: { value: "SERIE-001\nSERIE-002" } });
  fireEvent.change(screen.getByLabelText("Costo por unidad (USD)"), { target: { value: "10.50" } });
  fireEvent.click(screen.getByRole("button", { name: "Ingresar series" }));
  await waitFor(() => expect(fetchMock).toHaveBeenCalledWith("/api/backend/api/v1/inventory/licenses/bulk", expect.objectContaining({ method: "POST" })));
  const [, request] = fetchMock.mock.calls.find(([url]) => url.endsWith("/licenses/bulk"))!;
  expect(JSON.parse(request.body)).toEqual({ licenses: [
    { softwareId: "product-1", licenseKey: "SERIE-001", purchasePrice: 10.5, maxActivations: 1 },
    { softwareId: "product-1", licenseKey: "SERIE-002", purchasePrice: 10.5, maxActivations: 1 },
  ] });
  await screen.findByRole("status");
  expect(screen.getByLabelText("Números de serie")).toHaveValue("");
});

it("rejects duplicate series before sending the batch", async () => {
  render(<PhysicalInventoryPage />);
  await screen.findByRole("heading", { name: "Series de Equipo" });
  fireEvent.change(screen.getByLabelText("Números de serie"), { target: { value: "SERIE-001\nserie-001" } });
  fireEvent.change(screen.getByLabelText("Costo por unidad (USD)"), { target: { value: "10" } });
  fireEvent.click(screen.getByRole("button", { name: "Ingresar series" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("repetidos");
  expect(fetchMock.mock.calls.some(([url]) => url.endsWith("/licenses/bulk"))).toBe(false);
});
