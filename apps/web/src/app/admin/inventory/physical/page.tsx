"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import { apiFetch } from "@/lib/api";
import { formatCurrency, formatDateTime } from "@/lib/format";
import { useAdminGuard } from "@/components/admin/useAdminGuard";
import AdminHeader from "@/components/admin/AdminHeader";
import AdminActionButton from "@/components/admin/AdminActionButton";

type Product = { id: string; name: string; physicalProduct?: boolean; stockQuantity?: number; reservedQuantity?: number };
type Serial = { id: string; licenseKey: string; secondaryImei?: string; status: string; usedActivations: number; softwareId: string; purchasePrice: number; ownerEmail?: string };
type Page<T> = { content: T[]; totalPages: number };
type Assignment = { saleId: string; clientName: string; clientEmail: string; assignedAt: string };

export default function PhysicalInventoryPage() {
  const router = useRouter();
  const { user, allowed } = useAdminGuard("ADMIN_MANAGER");
  const [products, setProducts] = useState<Product[]>([]);
  const [productId, setProductId] = useState("");
  const [serials, setSerials] = useState<Serial[]>([]);
  const [keys, setKeys] = useState("");
  const [cost, setCost] = useState("");
  const [search, setSearch] = useState("");
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [historySerial, setHistorySerial] = useState<Serial | null>(null);
  const [history, setHistory] = useState<Assignment[]>([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState<string | null>(null);

  const loadProducts = useCallback(async () => {
    const data = await apiFetch<Product[]>("/api/backend/api/v1/store/products");
    const physical = data.filter((product) => product.physicalProduct);
    setProducts(physical);
    return physical;
  }, []);

  useEffect(() => {
    if (!allowed || !user) return;
    loadProducts().then((data) => {
      const requested = new URLSearchParams(window.location.search).get("productId");
      setProductId((current) => current || data.find((product) => product.id === requested)?.id || data[0]?.id || "");
    }).catch((err) => setError(err?.message || "No se pudieron cargar los productos."));
  }, [allowed, user, loadProducts]);

  const loadSerials = useCallback(async () => {
    if (!productId) { setSerials([]); return; }
    const rows: Serial[] = [];
    let page = 0;
    let totalPages = 1;
    do {
      const params = new URLSearchParams({ softwareId: productId, page: String(page), size: "200" });
      const data = await apiFetch<Page<Serial>>(`/api/backend/api/v1/inventory/licenses?${params}`);
      rows.push(...data.content);
      totalPages = data.totalPages;
      page += 1;
    } while (page < totalPages);
    setSerials(rows);
  }, [productId]);

  useEffect(() => {
    if (!allowed || !user) return;
    setLoading(true);
    setError(null);
    setSerials([]);
    setHistorySerial(null);
    loadSerials().catch((err) => setError(err?.message || "No se pudieron cargar las series."))
      .finally(() => setLoading(false));
  }, [allowed, user, loadSerials]);

  useEffect(() => {
    setHistory([]);
    setHistoryError(null);
    if (!historySerial) return;
    let active = true;
    setHistoryLoading(true);
    apiFetch<Assignment[]>(`/api/backend/api/v1/inventory/licenses/${historySerial.id}/assignments`)
      .then((data) => { if (active) setHistory(data); })
      .catch((err) => { if (active) setHistoryError(err?.message || "No se pudo cargar la entrega."); })
      .finally(() => { if (active) setHistoryLoading(false); });
    return () => { active = false; };
  }, [historySerial]);

  const entries = keys.split(/\r?\n/).map((key) => key.trim()).filter(Boolean);
  const selected = products.find((product) => product.id === productId);
  const available = serials.filter((serial) => serial.status === "ACTIVE" && serial.usedActivations === 0).length;
  const delivered = serials.filter((serial) => serial.usedActivations > 0).length;
  const filtered = useMemo(() => serials.filter((serial) =>
    `${serial.licenseKey} ${serial.secondaryImei || ""} ${serial.ownerEmail || ""}`.toLowerCase().includes(search.toLowerCase())
  ), [serials, search]);

  const refresh = async () => { await Promise.all([loadSerials(), loadProducts()]); };
  const addSerials = async () => {
    setError(null); setNotice(null);
    if (!productId || entries.length === 0 || cost.trim() === "" || !Number.isFinite(Number(cost)) || Number(cost) < 0) {
      setError("Selecciona un producto, ingresa sus series y un costo válido por unidad."); return;
    }
    if (entries.some((entry) => entry.split(",").length > 2)) {
      setError("Ingresa hasta dos IMEI por unidad."); return;
    }
    if (new Set(entries.map((key) => key.toLowerCase())).size !== entries.length) {
      setError("Hay números de serie repetidos en la carga. Cada unidad debe tener una serie única."); return;
    }
    setSaving(true);
    try {
      await apiFetch("/api/backend/api/v1/inventory/licenses/bulk", {
        method: "POST",
        body: JSON.stringify({ licenses: entries.map((entry) => {
          const [licenseKey, secondaryImei] = entry.split(",").map((part) => part.trim());
          return { softwareId: productId, licenseKey, secondaryImei: secondaryImei || undefined, purchasePrice: Number(cost), maxActivations: 1 };
        }) }),
      });
      setKeys("");
      setNotice(`Se ingresaron ${entries.length} unidades con su número de serie.`);
      await refresh();
    } catch (err: any) { setError(err?.message || "No se pudo ingresar las existencias."); }
    finally { setSaving(false); }
  };

  const changeSerial = async (serial: Serial, remove: boolean) => {
    if (remove && !window.confirm(`¿Eliminar la serie ${serial.licenseKey}?`)) return;
    setSaving(true); setError(null); setNotice(null);
    try {
      await apiFetch(`/api/backend/api/v1/inventory/licenses/${serial.id}`, remove ? { method: "DELETE" } : {
        method: "PATCH", body: JSON.stringify({ status: serial.status === "ACTIVE" ? "INACTIVE" : "ACTIVE" }),
      });
      setNotice(remove ? "Serie eliminada." : "Estado actualizado.");
      await refresh();
    } catch (err: any) { setError(err?.message || "No se pudo actualizar la serie."); }
    finally { setSaving(false); }
  };

  return <main className="flex-1">
    <AdminHeader title="Existencias físicas" subtitle="Catálogo · Control por número de serie" userEmail={user?.email || ""}
      onLogout={async () => { await apiFetch("/api/auth/logout", { method: "POST" }); router.push("/login"); }} />
    <section className="mx-auto max-w-7xl space-y-6 px-6 pb-16 pt-4">
      <div className="glass-panel rounded-3xl p-6">
        <h1 className="text-2xl font-semibold text-ink">Inventario por número de serie</h1>
        <p className="mt-2 text-sm text-slate-500">Cada serie identifica una unidad. Al confirmar una venta, su serie queda vinculada al cliente.</p>
        <div className="mt-4 flex flex-wrap items-end gap-4">
          <label className="flex min-w-64 flex-1 flex-col gap-2 text-sm">Producto
            <select aria-label="Producto" className="rounded-xl border border-slate-200 bg-white p-3" value={productId} disabled={saving || loading}
              onChange={(event) => { setProductId(event.target.value); setKeys(""); setNotice(null); }}>
              <option value="">Selecciona un producto</option>
              {products.map((product) => <option key={product.id} value={product.id}>{product.name}</option>)}
            </select>
          </label>
          <AdminActionButton disabled={saving || loading} onClick={async () => { setError(null); setLoading(true); try { await refresh(); } catch (err: any) { setError(err?.message || "No se pudo actualizar."); } finally { setLoading(false); } }}>Actualizar</AdminActionButton>
          <AdminActionButton onClick={() => router.push("/admin/inventory/products")}>Ir a productos</AdminActionButton>
        </div>
        {products.length === 0 && <p className="mt-4 text-sm">Crea primero un producto físico en Catálogo → Productos.</p>}
      </div>
      {error && <p role="alert" className="rounded-xl bg-red-50 p-4 text-red-700">{error}</p>}
      {notice && <p role="status" className="rounded-xl bg-emerald-50 p-4 text-emerald-700">{notice}</p>}
      <div className="grid gap-4 sm:grid-cols-3">
        {[["Disponibles", available], ["Entregadas", delivered], ["Total de series", serials.length]].map(([label, value]) =>
          <div key={label} className="glass-panel rounded-2xl p-5"><p className="text-sm text-slate-500">{label}</p><p className="mt-2 text-3xl font-semibold">{loading ? "…" : value}</p></div>)}
      </div>
      {selected && <div className="grid gap-6 lg:grid-cols-[0.8fr_1.2fr]">
        <div className="glass-panel rounded-3xl p-6">
          <h2 className="text-lg font-semibold">Ingresar existencias</h2>
          <p className="mt-2 text-sm text-slate-500">Ingresa una unidad por línea. Si tiene dos IMEI, sepáralos con una coma. Todas las unidades de esta carga tendrán el mismo costo.</p>
          <label className="mt-4 block text-sm">Números de serie
            <textarea aria-label="Números de serie" className="mt-2 min-h-48 w-full rounded-xl border border-slate-200 p-3 font-mono text-sm" value={keys} disabled={saving} onChange={(event) => setKeys(event.target.value)} placeholder={"SERIE-001\nSERIE-002"} />
          </label>
          <label className="mt-4 block text-sm">Costo por unidad (USD)
            <input aria-label="Costo por unidad (USD)" type="number" min="0" step="0.01" className="mt-2 w-full rounded-xl border border-slate-200 p-3" value={cost} disabled={saving} onChange={(event) => setCost(event.target.value)} />
          </label>
          <p className="my-4 text-sm">Unidades a ingresar: {entries.length}</p>
          <AdminActionButton variant="primary" disabled={saving || loading || entries.length === 0} onClick={addSerials}>{saving ? "Guardando…" : "Ingresar series"}</AdminActionButton>
        </div>
        <div className="glass-panel min-w-0 rounded-3xl p-6">
          <h2 className="text-lg font-semibold">Series de {selected.name}</h2>
          <input aria-label="Buscar serie o cliente" className="my-4 w-full rounded-xl border border-slate-200 p-3 text-sm" value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Buscar serie o cliente" />
          <div className="max-h-[600px] overflow-auto"><table className="w-full text-left text-sm">
            <thead><tr className="border-b border-slate-200"><th className="py-3">Serie / Estado</th><th>Costo</th><th>Acciones</th></tr></thead>
            <tbody>{filtered.map((serial) => <tr key={serial.id} className="border-b border-slate-100">
              <td className="py-3"><p className="break-all font-mono">{serial.licenseKey}{serial.secondaryImei ? ` / ${serial.secondaryImei}` : ""}</p><p className="mt-1 text-xs text-slate-500">{serial.usedActivations > 0 ? "Entregada" : serial.status === "ACTIVE" ? "Disponible" : "Inactiva"}</p></td>
              <td className="pr-3">{formatCurrency(serial.purchasePrice)}</td>
              <td><div className="flex flex-wrap gap-2">
                <button className="text-cyan-700 underline" onClick={() => setHistorySerial(serial)}>Ver entrega</button>
                {serial.usedActivations === 0 && <><button disabled={saving} className="text-slate-600 underline" onClick={() => changeSerial(serial, false)}>{serial.status === "ACTIVE" ? "Desactivar" : "Activar"}</button><button disabled={saving} className="text-red-600 underline" onClick={() => changeSerial(serial, true)}>Eliminar</button></>}
              </div></td>
            </tr>)}</tbody>
          </table>{!loading && filtered.length === 0 && <p className="py-6 text-sm text-slate-500">No hay series registradas para esta selección.</p>}</div>
          {historySerial && <div className="mt-5 rounded-xl border border-slate-200 p-4">
            <h3 className="font-semibold">Entrega de {historySerial.licenseKey}</h3>
            {historyLoading && <p>Cargando entrega…</p>}
            {historyError && <p role="alert">{historyError}</p>}
            {!historyLoading && !historyError && history.length === 0 && <p className="mt-2 text-sm">Esta serie no tiene entregas registradas.</p>}
            {history.map((item) => <p key={item.saleId} className="mt-2 text-sm">{item.clientName} · {item.clientEmail}<br />{formatDateTime(item.assignedAt)} · Venta {item.saleId}</p>)}
          </div>}
        </div>
      </div>}
    </section>
  </main>;
}
