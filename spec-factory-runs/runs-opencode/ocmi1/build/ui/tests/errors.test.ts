import { mount } from "@vue/test-utils";
import { describe, expect, it } from "vitest";
import { ApiError, errorText, problemType } from "../src/api";
import ProblemReport from "../src/components/ProblemReport.vue";

describe("problem types", () => {
  it.each([
    ["urn:problem-type:simpl:unauthorized", "unauthorized"],
    ["urn:problem-type:simpl:forbidden", "forbidden"],
    ["urn:problem-type:simpl:notAcceptable", "notAcceptable"],
    ["urn:problem-type:simpl:payloadTooLarge", "payloadTooLarge"],
    ["urn:problem-type:simpl:conflict", "conflict"],
    ["urn:problem-type:simpl:unsupportedMediaType", "unsupportedMediaType"],
    ["urn:problem-type:belgif:serviceUnavailable", "serviceUnavailable"],
    ["urn:problem-type:belgif:internalServerError", "internalServerError"],
    ["urn:problem-type:belgif:badRequest", "badRequest"],
    ["urn:problem-type:belgif:resourceNotFound", "resourceNotFound"],
    ["https://example.com/problems/invalidState", "invalidState"],
  ])("parses %s by its decided separator", (type, expected) => {
    expect(problemType({ type })).toBe(expected);
  });

  it("shows the decided role, conflict, size, media and dependency texts", () => {
    expect(errorText(new ApiError(403, { detail: "hidden" }))).toBe(
      "You are not authorized to perform this action.",
    );
    expect(errorText(new ApiError(409, { detail: "Already exists." }))).toBe(
      "Already exists.",
    );
    expect(errorText(new ApiError(413, { detail: "Too large." }))).toBe(
      "Too large.",
    );
    expect(errorText(new ApiError(415, { detail: "Unsupported." }))).toBe(
      "Unsupported.",
    );
    expect(errorText(new ApiError(406, { detail: "Not acceptable." }))).toBe(
      "Not acceptable.",
    );
    expect(errorText(new ApiError(500, { detail: "Failure detail." }))).toBe(
      "Something went wrong. Retry later or contact support. Failure detail.",
    );
    expect(errorText(new ApiError(503, { detail: "Retry detail." }))).toBe(
      "Something went wrong. Retry later or contact support. Retry detail.",
    );
  });

  it("renders every validation issue and warning in named regions", () => {
    const wrapper = mount(ProblemReport, {
      props: {
        issues: [
          { detail: "First problem", location: "line 2, column 3" },
          { detail: "Second problem", location: "document" },
        ],
        warnings: [
          {
            code: "externalReferenceSkipped",
            description: "Warning",
            location: "prefix",
          },
        ],
      },
    });
    expect(
      wrapper.find("section[aria-label='Validation report']").text(),
    ).toContain("2 errors found");
    expect(wrapper.text()).toContain("First problem");
    expect(wrapper.text()).toContain("Second problem");
    expect(
      wrapper.find("section[aria-label='Validation warnings']").text(),
    ).toContain("1 warning found");
  });
});
