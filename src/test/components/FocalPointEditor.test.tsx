import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { FocalPointEditor } from "@/components/media/FocalPointEditor";

describe("FocalPointEditor", () => {
  it("preserves the original ratio when a tall image is already loaded", () => {
    const complete = vi.spyOn(HTMLImageElement.prototype, "complete", "get").mockReturnValue(true);
    const width = vi.spyOn(HTMLImageElement.prototype, "naturalWidth", "get").mockReturnValue(900);
    const height = vi.spyOn(HTMLImageElement.prototype, "naturalHeight", "get").mockReturnValue(3600);
    try {
      const { container } = render(
        <FocalPointEditor open imageFile={new File(["image"], "tall.jpg")} imageUrl="blob:tall" onClose={vi.fn()} onSave={vi.fn()} />,
      );
      expect(container.querySelector<HTMLElement>("[data-photo-editor-stage]")?.style.aspectRatio).toBe("0.25");
    } finally {
      complete.mockRestore();
      width.mockRestore();
      height.mockRestore();
    }
  });

  it("offers publication aspect ratios and a reset action", () => {
    const imageFile = new File(["image"], "item.jpg", { type: "image/jpeg" });

    render(
      <FocalPointEditor
        open
        imageFile={imageFile}
        imageUrl="blob:item"
        onClose={vi.fn()}
        onSave={vi.fn()}
      />,
    );

    expect(screen.getByRole("button", { name: "Original" })).toHaveAttribute("aria-pressed", "true");
    fireEvent.click(screen.getByRole("button", { name: "1:1" }));
    expect(screen.getByRole("button", { name: "1:1" })).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByRole("button", { name: "Redefinir" })).toBeInTheDocument();
  });

  it("rotates the preview in 90 degree steps and resets it", () => {
    const imageFile = new File(["image"], "item.jpg", { type: "image/jpeg" });

    render(
      <FocalPointEditor
        open
        imageFile={imageFile}
        imageUrl="blob:item"
        onClose={vi.fn()}
        onSave={vi.fn()}
      />,
    );

    const preview = screen.getByAltText("Prévia da foto");
    fireEvent.click(screen.getByRole("button", { name: "Girar 90°" }));
    expect(preview).toHaveStyle({ transform: "rotate(90deg) scale(1)" });
    fireEvent.click(screen.getByRole("button", { name: "Girar 90°" }));
    expect(preview).toHaveStyle({ transform: "rotate(180deg) scale(1)" });
    fireEvent.click(screen.getByRole("button", { name: "Redefinir" }));
    expect(preview).toHaveStyle({ transform: "rotate(0deg) scale(1)" });
  });

  it("applies rotation to the exported image pixels", async () => {
    const context = {
      drawImage: vi.fn(),
      rotate: vi.fn(),
      translate: vi.fn(),
    };
    const getContext = vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(context as unknown as CanvasRenderingContext2D);
    const toBlob = vi.spyOn(HTMLCanvasElement.prototype, "toBlob").mockImplementation((callback) => callback(new Blob(["rotated"], { type: "image/jpeg" })));
    const onSave = vi.fn();

    const { container } = render(
      <FocalPointEditor
        open
        imageFile={new File(["image"], "item.jpg", { type: "image/jpeg" })}
        imageUrl="blob:item"
        onClose={vi.fn()}
        onSave={onSave}
      />,
    );

    const stage = container.querySelector<HTMLElement>("[data-photo-editor-stage]")!;
    Object.defineProperties(stage, {
      clientWidth: { value: 320 },
      clientHeight: { value: 400 },
    });
    const preview = screen.getByAltText("Prévia da foto");
    Object.defineProperties(preview, {
      naturalWidth: { value: 1200 },
      naturalHeight: { value: 800 },
    });
    fireEvent.load(preview);
    fireEvent.click(screen.getByRole("button", { name: "Girar 90°" }));
    fireEvent.click(screen.getByRole("button", { name: "Concluir" }));

    await waitFor(() => expect(onSave).toHaveBeenCalledOnce());
    expect(context.rotate).toHaveBeenCalledWith(Math.PI / 2);
    getContext.mockRestore();
    toBlob.mockRestore();
  });

  it("keeps editor actions at least 44 pixels tall", () => {
    render(
      <FocalPointEditor
        open
        imageFile={new File(["image"], "item.jpg", { type: "image/jpeg" })}
        imageUrl="blob:item"
        onClose={vi.fn()}
        onSave={vi.fn()}
      />,
    );

    expect(screen.getByRole("button", { name: "Cancelar ajuste" })).toHaveClass("min-h-11", "min-w-11");
    expect(screen.getByRole("button", { name: "Concluir" })).toHaveClass("min-h-11");
    expect(screen.getByRole("button", { name: "Girar 90°" })).toHaveClass("min-h-11");
    expect(screen.getByRole("button", { name: "Redefinir" })).toHaveClass("min-h-11");
  });
});
