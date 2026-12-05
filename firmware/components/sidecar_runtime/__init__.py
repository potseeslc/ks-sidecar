# SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
import esphome.codegen as cg
import esphome.config_validation as cv
from esphome.const import CONF_ID
from esphome.components.esp32 import include_builtin_idf_component
from ..sidecar_server import SidecarServer
from ..sidecar_display import SidecarDisplay
DEPENDENCIES = ['esp32', 'sidecar_server', 'sidecar_display']
ns = cg.esphome_ns.namespace('sidecar_runtime')
SidecarRuntime = ns.class_('SidecarRuntime', cg.Component)
CONFIG_SCHEMA = cv.Schema({
    cv.GenerateID(): cv.declare_id(SidecarRuntime),
    cv.Required('server'): cv.use_id(SidecarServer),
    cv.Required('display'): cv.use_id(SidecarDisplay),
}).extend(cv.COMPONENT_SCHEMA)
async def to_code(config):
    obj = cg.new_Pvariable(config[CONF_ID])
    await cg.register_component(obj, config)
    cg.add(obj.set_server(await cg.get_variable(config['server'])))
    cg.add(obj.set_display(await cg.get_variable(config['display'])))
    include_builtin_idf_component('json')
