# SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
import esphome.codegen as cg
import esphome.config_validation as cv
from esphome.const import CONF_ID
from esphome.components.esp32 import add_idf_sdkconfig_option
DEPENDENCIES = ['esp32', 'wifi']
ns = cg.esphome_ns.namespace('sidecar_identity')
SidecarIdentity = ns.class_('SidecarIdentity', cg.Component)
CONFIG_SCHEMA = cv.Schema({cv.GenerateID(): cv.declare_id(SidecarIdentity)}).extend(cv.COMPONENT_SCHEMA)
async def to_code(config):
    obj = cg.new_Pvariable(config[CONF_ID])
    await cg.register_component(obj, config)
    add_idf_sdkconfig_option('CONFIG_MBEDTLS_PEM_WRITE_C', True)
