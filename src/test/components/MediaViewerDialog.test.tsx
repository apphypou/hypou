import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import MediaViewerDialog from "@/components/MediaViewerDialog";

describe("MediaViewerDialog", () => {
  it("keeps the photo point under an off-center moving pinch, then hands off to one finger", () => {
    render(<MediaViewerDialog media={{ url: "/pinch.jpg", alt: "Pinça" }} onOpenChange={vi.fn()} />);
    const image = screen.getByRole("img", { name: "Pinça" });
    const stage = image.parentElement!;
    vi.spyOn(stage, "getBoundingClientRect").mockReturnValue({ left: 20, top: 30, width: 400, height: 800 } as DOMRect);
    const touch = (clientX: number, clientY: number) => ({ clientX, clientY });
    fireEvent.touchStart(stage, { touches: [touch(270, 530), touch(370, 530)], changedTouches: [touch(270, 530), touch(370, 530)] });
    fireEvent.touchMove(stage, { touches: [touch(235, 545), touch(435, 545)], changedTouches: [touch(235, 545), touch(435, 545)] });
    expect(image.style.transform).toBe("translate3d(-85px, -85px, 0) scale(2)");
    fireEvent.touchEnd(stage, { touches: [touch(235, 545)], changedTouches: [touch(435, 545)] });
    fireEvent.touchMove(stage, { touches: [touch(255, 555)], changedTouches: [touch(255, 555)] });
    expect(image.style.transform).toBe("translate3d(-65px, -75px, 0) scale(2)");
  });

  it("opens the image viewer and closes it through its visible control", () => {
    const onOpenChange = vi.fn();

    render(
      <MediaViewerDialog
        media={{ url: "https://example.com/item.jpg", alt: "Item salvo" }}
        onOpenChange={onOpenChange}
      />,
    );

    expect(screen.getByRole("dialog")).toBeVisible();
    expect(screen.getByRole("img", { name: "Item salvo" })).toBeVisible();

    fireEvent.click(screen.getByRole("button", { name: "Fechar mídia" }));
    expect(onOpenChange).toHaveBeenCalledWith(false);
  });
});
