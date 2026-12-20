import { lazy, Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import MarketingLayout from "@/components/landing/MarketingLayout";

const LinkCompartilhado = lazy(() => import("@/pages/LinkCompartilhado"));
const Baixar = lazy(() => import("@/pages/Baixar"));
const Teste = lazy(() => import("@/pages/Teste"));
const Termos = lazy(() => import("@/pages/Termos"));
const Privacidade = lazy(() => import("@/pages/Privacidade"));
const ExcluirConta = lazy(() => import("@/pages/ExcluirConta"));
const RouteFallback = () => <div className="marketing-loading" role="status">Carregando…</div>;

export default function MarketingRoutes() {
  return <Suspense fallback={<RouteFallback />}><Routes><Route element={<MarketingLayout />}>
    <Route path="/" element={<Baixar />} />
    <Route path="/baixar" element={<Baixar />} />
    <Route path="/teste" element={<Teste />} />
    <Route path="/termos" element={<Termos />} />
    <Route path="/privacidade" element={<Privacidade />} />
    <Route path="/usuario/:id" element={<LinkCompartilhado resource="usuario" />} />
    <Route path="/item/:id" element={<LinkCompartilhado resource="item" />} />
    <Route path="/excluir-conta" element={<ExcluirConta />} />
    <Route path="*" element={<Navigate replace to="/" />} />
  </Route></Routes></Suspense>;
}
