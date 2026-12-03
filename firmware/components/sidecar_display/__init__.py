# SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
import esphome.codegen as cg
import esphome.config_validation as cv
from esphome.const import CONF_ID
from esphome.components.lvgl.defines import add_lv_use
from esphome.components import font
DEPENDENCIES = ['lvgl']
ns = cg.esphome_ns.namespace('sidecar_display')
SidecarDisplay = ns.class_('SidecarDisplay', cg.Component)
CONFIG_SCHEMA = cv.Schema({cv.GenerateID(): cv.declare_id(SidecarDisplay), **{cv.Required(key): cv.use_id(font.Font) for key in ["body_font", "icon_font", "value_font", "small_font"]}}).extend(cv.COMPONENT_SCHEMA)
async def to_code(config):
    add_lv_use("image", "slider", "bar")
    obj = cg.new_Pvariable(config[CONF_ID])
    await cg.register_component(obj, config)

    fonts = [await cg.get_variable(config[key]) for key in ["body_font", "icon_font", "value_font", "small_font"]]
    cg.add(obj.set_fonts(*[f.get_lv_font() for f in fonts]))
