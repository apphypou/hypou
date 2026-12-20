import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import OfflineScreen from "@/components/OfflineScreen";

it("checks the connection again and reports that the device is still offline", () => {
  const checkConnection = vi.fn().mockReturnValueOnce(false).mockReturnValueOnce(true);
  render(<OfflineScreen onRetry={checkConnection} />);

  const retry = screen.getByRole("button", { name: "Tentar novamente" });
  fireEvent.click(retry);
  expect(checkConnection).toHaveBeenCalledOnce();
  expect(screen.getByRole("status")).toHaveTextContent("Seu aparelho ainda está sem conexão");

  fireEvent.click(retry);
  expect(checkConnection).toHaveBeenCalledTimes(2);
  expect(screen.getByRole("status")).not.toHaveTextContent("Seu aparelho ainda está sem conexão");
});

it("isolates the offline dialog and restores focus when the connection returns", async () => {
  function Editor({ offline }: { offline: boolean }) {
    return <>
      <button type="button">Salvar alterações</button>
      {offline && <OfflineScreen onRetry={() => false} />}
    </>;
  }

  const view = render(<Editor offline={false} />);
  const save = screen.getByRole("button", { name: "Salvar alterações" });
  save.focus();

  view.rerender(<Editor offline />);
  expect(screen.getByRole("dialog", { name: "Sem conexão" })).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Tentar novamente" })).toHaveFocus();
  expect(screen.queryByRole("button", { name: "Salvar alterações" })).not.toBeInTheDocument();

  view.rerender(<Editor offline={false} />);
  await waitFor(() => expect(save).toHaveFocus());
});
