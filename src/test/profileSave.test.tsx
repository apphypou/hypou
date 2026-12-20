import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import MeuPerfil from "@/pages/MeuPerfil";
import { Capacitor } from "@capacitor/core";

const state = vi.hoisted(() => ({
  profile: { user_id: "user-1", display_name: "Nome antigo", location: "Recife", bio: "Bio antiga" },
  save: vi.fn(), toast: vi.fn(), refetch: vi.fn(),
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "user-1" } }) }));
vi.mock("@/hooks/useProfile", () => ({ useProfile: () => ({
  profile: state.profile, items: [], stats: {}, refetchProfile: state.refetch, refetchItems: vi.fn(),
}) }));
vi.mock("@/hooks/useRatings", () => ({ useUserRatingsList: () => ({ data: [] }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: state.toast }) }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/MediaViewerDialog", () => ({ default: () => null }));
// Keep the page and profile service real; only replace the external database transport.
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  from: (table: string) => {
    if (table !== "profiles") throw new Error(`Unexpected table: ${table}`);
    const write = (input: object) => ({
      select: () => ({ abortSignal: () => ({ single: () => state.save(input) }) }),
    });
    return {
      upsert: write,
      update: (input: object) => ({ eq: (_key: string, userId: string) => write({ ...input, user_id: userId }) }),
    };
  },
} }));

async function editProfile() {
  renderWithProviders(<MeuPerfil />);
  fireEvent.click(screen.getByRole("button", { name: /Editar Perfil/i }));
  const form = within(screen.getByRole("dialog"));
  fireEvent.change(form.getByPlaceholderText("Seu nome"), { target: { value: "Nome novo" } });
  fireEvent.change(form.getByPlaceholderText("Cidade, Estado"), { target: { value: "São Paulo" } });
  fireEvent.change(form.getByPlaceholderText("Conte um pouco sobre você..."), { target: { value: "Bio nova" } });
  return form;
}

describe("profile save through the real page and service", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    state.refetch.mockReset();
    state.profile = { user_id: "user-1", display_name: "Nome antigo", location: "Recife", bio: "Bio antiga" };
    state.save.mockImplementation(async (input) => {
      state.profile = { ...state.profile, ...input };
      return { data: { ...state.profile }, error: null };
    });
  });
  afterEach(cleanup);

  it("opens the Android profile photo picker through a file input", () => {
    const platform = vi.spyOn(Capacitor, "getPlatform").mockReturnValue("android");
    const native = vi.spyOn(Capacitor, "isNativePlatform").mockReturnValue(true);
    const click = vi.spyOn(HTMLInputElement.prototype, "click");
    try {
      renderWithProviders(<MeuPerfil />);
      fireEvent.click(screen.getByRole("button", { name: "Alterar foto de perfil" }));
      expect(click).toHaveBeenCalledOnce();
      expect(click.mock.contexts[0]).toHaveAttribute("accept", "image/*");
    } finally {
      click.mockRestore();
      native.mockRestore();
      platform.mockRestore();
    }
  });

  it("exposes the profile form description and field labels to assistive technology", () => {
    renderWithProviders(<MeuPerfil />);
    fireEvent.click(screen.getByRole("button", { name: /Editar Perfil/i }));
    const dialog = screen.getByRole("dialog", { name: "Editar Perfil" });
    expect(dialog).toHaveAccessibleDescription("Atualize seu nome, sua localização e sua bio.");
    const form = within(dialog);
    expect(form.getByRole("textbox", { name: "Nome" })).toHaveValue("Nome antigo");
    expect(form.getByRole("textbox", { name: "Localização" })).toHaveValue("Recife");
    expect(form.getByRole("textbox", { name: "Bio" })).toHaveValue("Bio antiga");
  });

  it("saves name, location and bio together and shows them when reopened", async () => {
    const form = await editProfile();
    fireEvent.click(form.getByRole("button", { name: "Salvar" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(state.save).toHaveBeenCalledTimes(1);
    expect(state.profile).toEqual({ user_id: "user-1", display_name: "Nome novo", location: "São Paulo", bio: "Bio nova", latitude: null, longitude: null });
    fireEvent.click(screen.getByRole("button", { name: /Editar Perfil/i }));
    expect(screen.getByPlaceholderText("Conte um pouco sobre você...")).toHaveValue("Bio nova");
    expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Perfil atualizado!" }));
  });

  it("preserves all previous data and the form on a bio write error, then allows retry", async () => {
    const save = state.save.getMockImplementation()!;
    state.save.mockImplementation(async (input) => "bio" in input
      ? { data: null, error: new Error("Bio rejected by database") }
      : save(input));
    const form = await editProfile();
    fireEvent.click(form.getByRole("button", { name: "Salvar" }));
    await waitFor(() => expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Erro ao salvar" })));
    expect(state.toast).not.toHaveBeenCalledWith(expect.objectContaining({ title: "Perfil atualizado!" }));
    expect(state.profile).toEqual({ user_id: "user-1", display_name: "Nome antigo", location: "Recife", bio: "Bio antiga" });
    expect(form.getByPlaceholderText("Conte um pouco sobre você...")).toHaveValue("Bio nova");
    expect(form.getByRole("button", { name: "Salvar" })).toBeEnabled();
    expect(state.refetch).not.toHaveBeenCalled();
    state.save.mockImplementation(save);
    fireEvent.click(form.getByRole("button", { name: "Salvar" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(state.profile.bio).toBe("Bio nova");
  });

  it("finishes a confirmed save without waiting on an independent profile read", async () => {
    state.refetch.mockReturnValue(new Promise(() => {}));
    const form = await editProfile();
    fireEvent.click(form.getByRole("button", { name: "Salvar" }));

    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Perfil atualizado!" }));
    expect(state.profile.bio).toBe("Bio nova");
  });

  it("does not announce success before the database confirms persistence", async () => {
    let resolveSave!: (result: unknown) => void;
    state.save.mockImplementationOnce(() => new Promise(resolve => { resolveSave = resolve; }));
    const form = await editProfile();
    fireEvent.click(form.getByRole("button", { name: "Salvar" }));
    expect(form.getByRole("button", { name: "Salvar" })).toBeDisabled();
    expect(state.toast).not.toHaveBeenCalled();
    await act(async () => resolveSave({ data: null, error: null }));
    expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Erro ao salvar" }));
    expect(form.getByRole("button", { name: "Salvar" })).toBeEnabled();
  });
});
