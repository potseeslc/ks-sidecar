// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <string>
#include <cstring>

namespace sidecar {
// Presentation-only fallback for typography missing from bundled Montserrat.
// Keep protocol/model text unchanged; do not drop unrelated Unicode characters.
inline std::string display_text(const std::string &input) {
  struct Replacement { const char *from; const char *to; };
  static const Replacement replacements[] = {
      {"‘", "'"}, {"’", "'"}, {"‚", "'"}, {"‛", "'"},
      {"“", "\""}, {"”", "\""}, {"„", "\""}, {"‟", "\""},
      {"‐", "-"}, {"‑", "-"}, {"–", "-"}, {"—", "--"},
      {"−", "-"}, {"…", "..."}, {"\u00a0", " "}, {"\u202f", " "}};
  std::string output;
  output.reserve(input.size());
  for (size_t i = 0; i < input.size();) {
    bool matched = false;
    for (const auto &replacement : replacements) {
      const auto length = std::strlen(replacement.from);
      if (input.compare(i, length, replacement.from) == 0) {
        output += replacement.to;
        i += length;
        matched = true;
        break;
      }
    }
    if (!matched) output += input[i++];
  }
  return output;
}
}  // namespace sidecar
