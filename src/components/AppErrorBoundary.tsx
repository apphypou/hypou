import { Component, type ReactNode } from "react";
import { createTraceId, logError } from "@/lib/observability";

export default class AppErrorBoundary extends Component<{children: ReactNode}, {failed: boolean}> {
  state = {failed:false};
  static getDerivedStateFromError() { return {failed:true}; }
  componentDidCatch(error: Error) {
    logError("app.render_failed","render",createTraceId("render"),error);
  }
  render() {
    if (!this.state.failed) return this.props.children;
    return <main role="alert" className="flex min-h-dvh flex-col items-center justify-center gap-4 bg-background p-6 text-center text-foreground">
      <h1 className="text-xl font-bold">Não foi possível abrir esta tela</h1>
      <p>Reabra o app para tentar novamente.</p>
      <button className="app-button-primary" onClick={() => window.location.reload()}>Tentar novamente</button>
    </main>;
  }
}
