#include "../../firmware/components/sidecar_display/display_text.h"
#include <cassert>
int main() {
  assert(sidecar::display_text("It’s 68°F. Don’t forget London’s lights.") == "It's 68°F. Don't forget London's lights.");
  assert(sidecar::display_text("“Hello”—then… ‘goodbye’") == "\"Hello\"--then... 'goodbye'");
  assert(sidecar::display_text("10–20\u00a0°F / −5\u202f°C") == "10-20 °F / -5 °C");
  assert(sidecar::display_text("Already 'quoted' / 30%") == "Already 'quoted' / 30%");
  assert(sidecar::display_text("Björk • 東京") == "Björk • 東京");
  assert(sidecar::display_text("").empty());
  const std::string input = "It’s fine";
  const auto once = sidecar::display_text(input);
  assert(input == "It’s fine");
  assert(sidecar::display_text(once) == once);
}
