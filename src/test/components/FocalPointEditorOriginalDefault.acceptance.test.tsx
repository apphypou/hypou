import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { FocalPointEditor } from "@/components/media/FocalPointEditor";

describe("FocalPointEditor original aspect ratio default", () => {
  it("preselects the original image proportion", () => {
    render(
      <FocalPointEditor
        open
        imageFile={new File(["image"], "item.jpg", { type: "image/jpeg" })}
        imageUrl="blob:item"
        onClose={vi.fn()}
        onSave={vi.fn()}
      />,
    );

    expect(screen.getByRole("button", { name: "Original" })).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByRole("button", { name: "4:5" })).toHaveAttribute("aria-pressed", "false");
  });
});
