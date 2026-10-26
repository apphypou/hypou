import { afterEach, expect, it, vi } from "vitest";
import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import OnboardingTour from "@/components/OnboardingTour";

const { getProfile, updateProfile } = vi.hoisted(() => ({ getProfile: vi.fn(), updateProfile: vi.fn() }));
vi.mock("@/services/profileService", () => ({ getProfile, updateProfile }));
afterEach(() => { cleanup(); vi.clearAllMocks(); localStorage.clear(); });

it.each([false, null])("waits for profile onboarding before showing the tour: %s", async (completed) => {
  getProfile.mockResolvedValue(completed === null ? null : { onboarding_completed: completed, product_tour_completed_at: null });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><OnboardingTour userId="incomplete-profile" /></QueryClientProvider>);
  await waitFor(() => expect(client.getQueryState(["product-tour", "incomplete-profile"])?.status).toBe("success"));
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  expect(updateProfile).not.toHaveBeenCalled();
});
