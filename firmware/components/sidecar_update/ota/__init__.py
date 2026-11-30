# SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
import esphome.codegen as cg
import esphome.config_validation as cv
from esphome.components.ota import OTAComponent, BASE_OTA_SCHEMA, ota_to_code
from esphome.const import CONF_ID
from esphome.components.safe_mode import SafeModeComponent
from ...sidecar_runtime import SidecarRuntime
DEPENDENCIES = ['esp32', 'sidecar_runtime']
ns = cg.esphome_ns.namespace('sidecar_update')
NativeUpdate = ns.class_('NativeUpdate', OTAComponent)
BootHealth = ns.class_('BootHealth', cg.Component)
CONFIG_SCHEMA = cv.Schema({cv.GenerateID(): cv.declare_id(NativeUpdate), cv.GenerateID('health_id'): cv.declare_id(BootHealth), cv.Required('runtime'): cv.use_id(SidecarRuntime), cv.Required('safe_mode'): cv.use_id(SafeModeComponent)}).extend(BASE_OTA_SCHEMA).extend(cv.COMPONENT_SCHEMA)
async def to_code(config):
    obj = cg.new_Pvariable(config[CONF_ID])
    await cg.register_component(obj, config)
    await ota_to_code(obj, config)
    runtime = await cg.get_variable(config['runtime'])
    cg.add(runtime.set_update_sink(obj))

    health = cg.new_Pvariable(config['health_id'])
    await cg.register_component(health, config)
    cg.add(health.set_runtime(await cg.get_variable(config['runtime'])))
    cg.add(health.set_safe_mode(await cg.get_variable(config['safe_mode'])))
